package com.pdfallrounder.app.presentation.ui.reader

import android.graphics.Bitmap
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages a single PDFium document via [NativePdfBridge].
 *
 * All native calls happen on [Dispatchers.IO]. The caller must ensure
 * the [documentHandle] is valid before calling any page-related method.
 */
class PDFRenderer {

    var documentHandle: Long = 0L
        private set

    var pageCount: Int = 0
        private set

    // LRU page handle cache — keeps at most the last 5 pages loaded.
    // nativeClosePage is thread-safe (guarded by the native mutex), so no
    // extra lock is needed here — the cache's own synchronizedMap semantics
    // during getOrPut are sufficient.
    private val pageHandleCache = object : LinkedHashMap<Int, Long>(5, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Long>): Boolean {
            if (size > 5) {
                NativePdfBridge.nativeClosePage(eldest.value)
                return true
            }
            return false
        }
    }

    /** The password used to open this document, if any. */
    var lastPassword: String? = null
        private set

    /** Open a document at [path]. Initialises PDFium on first call. */
    suspend fun open(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        close() // Ensure previous document is closed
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
        pageHandleCache.clear()
        lastPassword = null
        Result.success(Unit)
    }

    /** Open a password-protected document. Returns ERR_PASSWORD (4) if wrong. */
    suspend fun openWithPassword(path: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        close() // Ensure previous document is closed
        val handle = NativePdfBridge.nativeOpenDocWithPassword(path, password)
        if (handle == 0L) {
            val err = NativePdfBridge.nativeGetLastError()
            return@withContext Result.failure(
                RuntimeException("Failed to open PDF (error=$err)")
            )
        }
        documentHandle = handle
        pageCount = NativePdfBridge.nativeGetPageCount(handle)
        pageHandleCache.clear()
        lastPassword = password
        Result.success(Unit)
    }

    /** Get the page dimensions. Pair(width, height) in points. */
    suspend fun getPageSize(pageIndex: Int): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val pageHandle = getOrLoadPage(pageIndex)
        if (pageHandle == 0L) return@withContext Pair(0, 0)
        val packed = NativePdfBridge.nativeGetPageSize(pageHandle)
        val width = (packed shr 32).toInt()
        val height = (packed and 0xFFFF_FFFFL).toInt()
        Pair(width, height)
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
        val pageHandle = getOrLoadPage(pageIndex)
        if (pageHandle == 0L) return@withContext null

        val pixels = NativePdfBridge.nativeRenderPageBitmap(
            documentHandle, pageHandle, widthPx, heightPx
        ) ?: return@withContext null

        // nativeRenderPageBitmap returns raw BGRA pixels — create Bitmap directly
        try {
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(pixels))
            bitmap
        } catch (e: OutOfMemoryError) {
            // Prevent the bitmap from being leaked if allocation fails after pixel data is ready.
            android.util.Log.e("PDFRenderer", "OOM rendering page $pageIndex at ${widthPx}x$heightPx")
            null
        }
    }

    // ── Phase 3: Enhanced Rendering ──

    /**
     * Render a page at a specific DPI (dots per inch).
     * Standard PDF is 72 DPI; 150 is medium quality; 300 is print quality.
     */
    suspend fun renderPageAtDpi(
        pageIndex: Int,
        dpi: Int,
        bitmap: Bitmap? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        val pageHandle = getOrLoadPage(pageIndex)
        if (pageHandle == 0L) return@withContext null

        val size = NativePdfBridge.nativeGetPageDimensions(pageHandle)
        if (size.isEmpty() || size[0] <= 0f || size[1] <= 0f) return@withContext null

        val scale = dpi / 72f
        val widthPx = (size[0] * scale).toInt()
        val heightPx = (size[1] * scale).toInt()

        val target = bitmap ?: try {
            Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("PDFRenderer", "OOM creating bitmap for DPI $dpi")
            return@withContext null
        }

        val success = NativePdfBridge.nativeRenderPageToBitmap(
            pageHandle, target, 0, 0, widthPx, heightPx, 0, 0
        )
        if (success) target else null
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
        val handle = synchronized(pageHandleCache) {
            pageHandleCache.remove(pageIndex)
        } ?: return
        NativePdfBridge.nativeClosePage(handle)
    }

    /** Release all cached page handles. */
    fun releaseAllPages() {
        synchronized(pageHandleCache) {
            pageHandleCache.values.forEach { NativePdfBridge.nativeClosePage(it) }
            pageHandleCache.clear()
        }
    }

    /** Close the document and release all native resources.
     * PDFium library lifecycle is managed by PDFAllRounderApp — do NOT call nativeDestroy here. */
    suspend fun close() = withContext(Dispatchers.IO) {
        releaseAllPages()
        if (documentHandle != 0L) {
            NativePdfBridge.nativeCloseDocument(documentHandle)
            documentHandle = 0L
        }
    }

    // ── Internals ──

    private fun getOrLoadPage(pageIndex: Int): Long {
        return synchronized(pageHandleCache) {
            pageHandleCache.getOrPut(pageIndex) {
                NativePdfBridge.nativeLoadPage(documentHandle, pageIndex)
            }
        }
    }
}
