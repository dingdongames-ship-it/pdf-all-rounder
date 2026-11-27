package com.pdfallrounder.app.data.repository

import android.graphics.Bitmap
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

interface PdfConverterRepository {
    suspend fun imagesToPdf(bitmaps: List<Bitmap>, outputPath: String): Result<String>
    suspend fun textToPdf(text: String, outputPath: String): Result<String>
}

@Singleton
class PdfConverterRepositoryImpl @Inject constructor() : PdfConverterRepository {

    override suspend fun imagesToPdf(bitmaps: List<Bitmap>, outputPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            val docHandle = NativePdfBridge.nativeCreateEmptyDocument()
            if (docHandle == 0L) return@withContext Result.failure(RuntimeException("Failed to create PDF"))

            var saved = false
            try {
                for (bitmap in bitmaps) {
                    val w = bitmap.width
                    val h = bitmap.height
                    val pixels = ByteArray(w * h * 4)
                    val buf = ByteBuffer.allocate(w * h * 4)
                    bitmap.copyPixelsToBuffer(buf)
                    buf.rewind()
                    buf.get(pixels)

                    if (!NativePdfBridge.nativeAddPageFromImage(docHandle, w, h, pixels)) {
                        return@withContext Result.failure(RuntimeException("Failed to add page from image"))
                    }
                }
                // nativeSaveNewDocument closes the doc handle internally.
                saved = NativePdfBridge.nativeSaveNewDocument(docHandle, outputPath)
                if (saved) Result.success(outputPath)
                else Result.failure(RuntimeException("Failed to save PDF"))
            } finally {
                // Recycle bitmaps that were passed in — they're no longer needed
                // after pixel data has been copied to native.
                for (bitmap in bitmaps) {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
                // nativeSaveNewDocument already closes the handle on success.
                // Only close on failure to avoid double-close.
                if (!saved) {
                    NativePdfBridge.nativeCloseDocument(docHandle)
                }
            }
        }

    override suspend fun textToPdf(text: String, outputPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            // Real (selectable, searchable) text via the Android framework PDF writer.
            try {
                if (text.isBlank()) return@withContext Result.failure(IllegalArgumentException("Text is empty"))
                val writer = com.pdfallrounder.app.data.document.StyledPdfWriter()
                for (line in text.replace("\r\n", "\n").lines()) {
                    writer.paragraph(line, com.pdfallrounder.app.data.document.StyledPdfWriter.Style(sizePt = 11f, spacingAfter = 2f))
                }
                writer.writeTo(java.io.File(outputPath))
                Result.success(outputPath)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
