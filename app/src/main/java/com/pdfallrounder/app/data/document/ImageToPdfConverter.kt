package com.pdfallrounder.app.data.document

import android.graphics.BitmapFactory
import com.pdfallrounder.app.native.PDFBridge
import java.io.File
import java.nio.ByteBuffer

/**
 * Converts a list of image files into a single multi-page PDF.
 */
object ImageToPdfConverter {

    fun convert(imagePaths: List<String>, outputPath: String): Boolean {
        if (imagePaths.isEmpty()) return false

        val docHandle = PDFBridge.nativeCreateEmptyDocument()
        if (docHandle == 0L) return false

        var allOk = true
        var pagesAdded = 0
        for (path in imagePaths) {
            val bitmap = BitmapFactory.decodeFile(path) ?: continue
            
            val w = bitmap.width
            val h = bitmap.height
            val pixels = ByteArray(w * h * 4)
            val buf = ByteBuffer.allocate(w * h * 4)
            bitmap.copyPixelsToBuffer(buf)
            buf.rewind()
            buf.get(pixels)
            bitmap.recycle()

            if (!PDFBridge.nativeAddPageFromImage(docHandle, w, h, pixels)) {
                allOk = false
            } else {
                pagesAdded++
            }
        }

        return if (allOk && pagesAdded > 0) {
            PDFBridge.nativeSaveNewDocument(docHandle, outputPath)
        } else {
            PDFBridge.nativeCloseDocument(docHandle)
            false
        }
    }
}
