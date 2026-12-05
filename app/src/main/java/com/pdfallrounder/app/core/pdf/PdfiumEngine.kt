package com.pdfallrounder.app.core.pdf

import android.graphics.Bitmap
import android.util.LruCache
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.util.concurrent.Executors

class PdfiumEngine {
    private val singleThreadDispatcher: CoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "PdfiumNativeWorker").apply { isDaemon = true }
        }.asCoroutineDispatcher()

    init {
        // nativeInit is called in PDFAllRounderApp, but we ensure it here too if needed
        // NativePdfBridge.nativeInit() 
    }

    suspend fun openDocument(filePath: String, password: String? = null): Result<PdfDocumentHandle> =
        withContext(singleThreadDispatcher) {
            val handle = if (password != null) {
                NativePdfBridge.nativeOpenDocWithPassword(filePath, password)
            } else {
                NativePdfBridge.nativeOpenDocument(filePath)
            }
            
            if (handle != 0L) {
                Result.success(PdfDocumentHandle(handle, singleThreadDispatcher))
            } else {
                val err = NativePdfBridge.nativeGetLastError()
                Result.failure(IllegalStateException("Failed to open PDF (error=$err) at path: $filePath"))
            }
        }
}

class PdfDocumentHandle(
    private val docHandle: Long,
    private val dispatcher: CoroutineDispatcher,
    private val maxCachedPages: Int = 5
) : Closeable {
    private val mutex = Mutex()
    @Volatile
    private var isClosed = false

    // LRU Cache that automatically triggers native page release
    private val pageCache = object : LruCache<Int, Long>(maxCachedPages) {
        override fun entryRemoved(evicted: Boolean, key: Int?, oldValue: Long?, newValue: Long?) {
            if (oldValue != null && oldValue != 0L) {
                NativePdfBridge.nativeClosePage(oldValue)
            }
        }
    }

    suspend fun getPageCount(): Int = withContext(dispatcher) {
        mutex.withLock {
            ensureOpen()
            NativePdfBridge.nativeGetPageCount(docHandle)
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        width: Int,
        height: Int,
        flags: Int = 0x01 // 0x01 = Render annotations
    ): Result<Bitmap> = withContext(dispatcher) {
        mutex.withLock {
            ensureOpen()
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val pageHandle = getOrLoadPage(pageIndex)

            val success = NativePdfBridge.nativeRenderPageToBitmap(
                pageHandle = pageHandle,
                bitmap = bitmap,
                startX = 0,
                startY = 0,
                sizeX = width,
                sizeY = height,
                rotate = 0,
                flags = flags
            )

            if (success) Result.success(bitmap)
            else Result.failure(RuntimeException("Native rendering failed for page $pageIndex"))
        }
    }

    private fun getOrLoadPage(pageIndex: Int): Long {
        pageCache.get(pageIndex)?.let { return it }
        val newPageHandle = NativePdfBridge.nativeLoadPage(docHandle, pageIndex)
        if (newPageHandle == 0L) throw IllegalStateException("Failed to open page $pageIndex")
        pageCache.put(pageIndex, newPageHandle)
        return newPageHandle
    }

    private fun ensureOpen() {
        if (isClosed) throw IllegalStateException("Document handle is already closed.")
    }

    override fun close() {
        if (isClosed) return
        pageCache.evictAll()
        NativePdfBridge.nativeCloseDocument(docHandle)
        isClosed = true
    }
}
