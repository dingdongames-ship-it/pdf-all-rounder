package com.pdfallrounder.app.presentation.ui.reader

import android.graphics.Bitmap
import com.pdfallrounder.app.native.PDFBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages a single PDFium document via [PDFBridge].
 *
 * All native calls happen on [Dispatchers.IO]. The caller must ensure
 * the [documentHandle] is valid before calling any page-related method.
 */
class PDFRenderer {

    var documentHandle: Long = 0L
        private set

    var pageCount: Int = 0
        private set

    // LRU page handle cache — keeps at most the last 5 pages loaded
    private val pageHandleCache = object : LinkedHashMap<Int, Long>(5, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Long>): Boolean {
            if (size > 5) {
                synchronized(this@PDFRenderer) {
                    PDFBridge.nativeClosePage(eldest.value)
                }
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
        val handle = PDFBridge.nativeOpenDocument(path)
        if (handle == 0L) {
            val err = PDFBridge.nativeGetLastError()
            lastPassword = null
            return@withContext Result.failure(
                RuntimeException("Failed to open PDF (error=$err)")
            )
        }
        documentHandle = handle
        pageCount = PDFBridge.nativeGetPageCount(handle)
        pageHandleCache.clear()
        lastPassword = null
        Result.success(Unit)
    }

    /** Open a password-protected document. Returns ERR_PASSWORD (4) if wrong. */
    suspend fun openWithPassword(path: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        close() // Ensure previous document is closed
        val handle = PDFBridge.nativeOpenDocWithPassword(path, password)
        if (handle == 0L) {
            val err = PDFBridge.nativeGetLastError()
            return@withContext Result.failure(
                RuntimeException("Failed to open PDF (error=$err)")
            )
        }
        documentHandle = handle
        pageCount = PDFBridge.nativeGetPageCount(handle)
        pageHandleCache.clear()
        lastPassword = password
        Result.success(Unit)
    }

    /** Get the page dimensions. Pair(width, height) in points. */
    suspend fun getPageSize(pageIndex: Int): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val pageHandle = getOrLoadPage(pageIndex)
        if (pageHandle == 0L) return@withContext Pair(0, 0)
        val packed = PDFBridge.nativeGetPageSize(pageHandle)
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

        val pixels = PDFBridge.nativeRenderPageBitmap(
            documentHandle, pageHandle, widthPx, heightPx
        ) ?: return@withContext null

        // nativeRenderPageBitmap returns raw BGRA pixels — create Bitmap directly
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(pixels))
        bitmap
    }

    /** Release the page handle for [pageIndex] if loaded. */
    fun releasePage(pageIndex: Int) {
        val handle = synchronized(pageHandleCache) {
            pageHandleCache.remove(pageIndex)
        } ?: return
        PDFBridge.nativeClosePage(handle)
    }

    /** Release all cached page handles. */
    fun releaseAllPages() {
        synchronized(pageHandleCache) {
            pageHandleCache.values.forEach { PDFBridge.nativeClosePage(it) }
            pageHandleCache.clear()
        }
    }

    /** Close the document and release all native resources.
     * PDFium library lifecycle is managed by PDFAllRounderApp — do NOT call nativeDestroy here. */
    suspend fun close() = withContext(Dispatchers.IO) {
        releaseAllPages()
        if (documentHandle != 0L) {
            PDFBridge.nativeCloseDocument(documentHandle)
            documentHandle = 0L
        }
    }

    // ── Internals ──

    private fun getOrLoadPage(pageIndex: Int): Long {
        return synchronized(pageHandleCache) {
            pageHandleCache.getOrPut(pageIndex) {
                PDFBridge.nativeLoadPage(documentHandle, pageIndex)
            }
        }
    }
}
