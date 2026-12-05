package com.pdfallrounder.app.presentation.ui.reader

import android.graphics.Bitmap
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages a single PDFium document via [NativePdfBridge].
 *
 * Callers render several pages at once (visible pages, prefetch, thumbnails), and the
 * screen may close the document while a render is still running. Every sequence that
 * takes a page handle and uses it therefore runs under [lock], together with every
 * eviction, release and close. Without that, one render could evict and close a page
 * that another render is still drawing, which is a native use-after-free crash.
 *
 * Lock order is always this JVM lock first, then the native mutex inside each JNI call,
 * so it cannot deadlock with code that calls [NativePdfBridge] directly.
 */
class PDFRenderer {

    private val lock = Any()

    @Volatile
    var documentHandle: Long = 0L
        private set

    @Volatile
    var pageCount: Int = 0
        private set

    // LRU page handle cache — keeps at most the last MAX_CACHED_PAGES pages loaded.
    // Only touched while holding [lock].
    private val pageHandleCache = object : LinkedHashMap<Int, Long>(MAX_CACHED_PAGES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Long>): Boolean {
            if (size > MAX_CACHED_PAGES) {
                NativePdfBridge.nativeClosePage(eldest.value)
                return true
            }
            return false
        }
    }

    /** The password used to open this document, if any. */
    @Volatile
    var lastPassword: String? = null
        private set

    /** Open a document at [path]. Initialises PDFium on first call. */
    suspend fun open(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            closeLocked() // Ensure previous document is closed
            val handle = NativePdfBridge.nativeOpenDocument(path)
            if (handle == 0L) {
                val err = NativePdfBridge.nativeGetLastError()
                lastPassword = null
                return@withContext Result.failure(
                    RuntimeException("Failed to open PDF (error=$err)")
                )
            }
            documentHandle = handle
            pageCount = NativePdfBridge.nativeGetPageCount(handle)
            lastPassword = null
            Result.success(Unit)
        }
    }

    /** Open a password-protected document. Returns ERR_PASSWORD (4) if wrong. */
    suspend fun openWithPassword(path: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            closeLocked() // Ensure previous document is closed
            val handle = NativePdfBridge.nativeOpenDocWithPassword(path, password)
            if (handle == 0L) {
                val err = NativePdfBridge.nativeGetLastError()
                return@withContext Result.failure(
                    RuntimeException("Failed to open PDF (error=$err)")
                )
            }
            documentHandle = handle
            pageCount = NativePdfBridge.nativeGetPageCount(handle)
            lastPassword = password
            Result.success(Unit)
        }
    }

    /** Get the page dimensions. Pair(width, height) in points. */
    suspend fun getPageSize(pageIndex: Int): Pair<Int, Int> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val pageHandle = getOrLoadPageLocked(pageIndex)
            if (pageHandle == 0L) return@withContext Pair(0, 0)
            val packed = NativePdfBridge.nativeGetPageSize(pageHandle)
            val width = (packed shr 32).toInt()
            val height = (packed and 0xFFFF_FFFFL).toInt()
            Pair(width, height)
        }
    }

    /**
     * Render a page to an Android [Bitmap].
     *
     * @param pageIndex Zero-based page number.
     * @param widthPx Desired output width in pixels.
     * @param heightPx Desired output height in pixels.
     * @return The rendered Bitmap, or null on failure.
     */
    suspend fun renderPage(
        pageIndex: Int,
        widthPx: Int,
        heightPx: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        val pixels = synchronized(lock) {
            val pageHandle = getOrLoadPageLocked(pageIndex)
            if (pageHandle == 0L) return@withContext null
            NativePdfBridge.nativeRenderPageBitmap(
                documentHandle, pageHandle, widthPx, heightPx
            )
        } ?: return@withContext null

        // nativeRenderPageBitmap returns raw BGRA pixels — create Bitmap directly.
        // The pixels are a JVM copy, so this part needs no lock.
        try {
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(pixels))
            bitmap
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("PDFRenderer", "OOM rendering page $pageIndex at ${widthPx}x$heightPx")
            null
        }
    }

    // ── Phase 3: Enhanced Rendering ──

    /**
     * Render a page at a specific DPI (dots per inch).
     * Standard PDF is 72 DPI; 150 is medium quality; 300 is print quality.
     * The longest side is capped at [MAX_DPI_RENDER_SIDE] px, keeping the aspect ratio.
     *
     * [bitmap] is an optional reuse target. It is used only when it is mutable and exactly
     * matches the computed size; otherwise it is ignored and a new bitmap is returned.
     */
    suspend fun renderPageAtDpi(
        pageIndex: Int,
        dpi: Int,
        bitmap: Bitmap? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        // Page size and pixels come from the same locked section; the page handle never
        // leaves it. Bitmap creation happens outside the lock.
        var widthPx = 0
        var heightPx = 0
        val pixels = synchronized(lock) {
            val pageHandle = getOrLoadPageLocked(pageIndex)
            if (pageHandle == 0L) return@withContext null

            val packed = NativePdfBridge.nativeGetPageSize(pageHandle)
            val wPt = (packed shr 32).toInt()
            val hPt = (packed and 0xFFFF_FFFFL).toInt()
            if (wPt <= 0 || hPt <= 0 || dpi <= 0) return@withContext null

            var scale = dpi / 72f
            val longest = maxOf(wPt, hPt) * scale
            if (longest > MAX_DPI_RENDER_SIDE) scale *= MAX_DPI_RENDER_SIDE / longest
            widthPx = maxOf(1, (wPt * scale).toInt())
            heightPx = maxOf(1, (hPt * scale).toInt())

            NativePdfBridge.nativeRenderPageBitmap(documentHandle, pageHandle, widthPx, heightPx)
        } ?: return@withContext null

        try {
            val target = bitmap?.takeIf {
                it.isMutable && it.width == widthPx && it.height == heightPx &&
                    it.config == Bitmap.Config.ARGB_8888
            } ?: Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            target.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(pixels))
            target
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("PDFRenderer", "OOM rendering page $pageIndex at DPI $dpi")
            null
        }
    }

    /**
     * Phase 3: Pre-render a range of pages for smooth scrolling.
     * Returns a map of pageIndex to Bitmap for successfully rendered pages.
     */
    suspend fun preRenderPages(
        startPage: Int,
        endPage: Int,
        widthPx: Int,
        heightPx: Int
    ): Map<Int, Bitmap> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<Int, Bitmap>()
        for (i in startPage until endPage) {
            if (i < 0 || i >= pageCount) continue
            val bitmap = renderPage(i, widthPx, heightPx)
            if (bitmap != null) {
                result[i] = bitmap
            }
        }
        result
    }

    /** Release the page handle for [pageIndex] if loaded. */
    fun releasePage(pageIndex: Int) {
        synchronized(lock) {
            val handle = pageHandleCache.remove(pageIndex) ?: return
            NativePdfBridge.nativeClosePage(handle)
        }
    }

    /** Release all cached page handles. */
    fun releaseAllPages() {
        synchronized(lock) { releaseAllPagesLocked() }
    }

    /**
     * Run [block] on the open document with no page handles loaded and no render in
     * progress. Use it for edits that change the page tree (delete, insert, reorder),
     * which would otherwise invalidate page handles another render is holding.
     */
    fun <T> withExclusiveDocument(block: (docHandle: Long) -> T): T =
        synchronized(lock) {
            releaseAllPagesLocked()
            try {
                block(documentHandle)
            } finally {
                // The block may have added or removed pages.
                if (documentHandle != 0L) pageCount = NativePdfBridge.nativeGetPageCount(documentHandle)
            }
        }

    /** Close the document and release all native resources.
     * PDFium library lifecycle is managed by PDFAllRounderApp — do NOT call nativeDestroy here. */
    suspend fun close() = withContext(Dispatchers.IO) {
        synchronized(lock) { closeLocked() }
    }

    // ── Internals (call only while holding [lock]) ──

    private fun releaseAllPagesLocked() {
        pageHandleCache.values.forEach { NativePdfBridge.nativeClosePage(it) }
        pageHandleCache.clear()
    }

    private fun closeLocked() {
        releaseAllPagesLocked()
        if (documentHandle != 0L) {
            NativePdfBridge.nativeCloseDocument(documentHandle)
            documentHandle = 0L
            pageCount = 0
        }
    }

    private fun getOrLoadPageLocked(pageIndex: Int): Long {
        // A render can still be queued after the screen closed the document.
        if (documentHandle == 0L || pageIndex < 0 || pageIndex >= pageCount) return 0L
        pageHandleCache[pageIndex]?.let { return it }
        val handle = NativePdfBridge.nativeLoadPage(documentHandle, pageIndex)
        // Never cache a failed load: it would pin a 0 handle and later "close" it.
        if (handle != 0L) pageHandleCache[pageIndex] = handle
        return handle
    }

    private companion object {
        const val MAX_CACHED_PAGES = 5
        const val MAX_DPI_RENDER_SIDE = 4000
    }
}
