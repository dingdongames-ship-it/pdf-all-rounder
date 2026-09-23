package com.pdfallrounder.app.data.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import java.nio.ByteBuffer

/**
 * Converts plain text into a multi-page PDF.
 *
 * The text is wrapped to an A4 page at 150 dpi, each page is drawn onto a
 * white [Bitmap], and the pixel buffer is handed to the native PDFium bridge
 * exactly the same way the scanner assembles image pages (so the pixel byte
 * order matches the C++ consumer). The document handle is created, populated,
 * and closed by the native side via [NativePdfBridge.nativeSaveNewDocument].
 */
object TextToPdfConverter {

    // A4 at 150 dpi ≈ 1240 × 1754 px.
    private const val PAGE_WIDTH = 1240
    private const val PAGE_HEIGHT = 1754
    private const val MARGIN_PX = 96
    private const val FONT_SIZE = 26f
    private const val LINE_HEIGHT = 40f

    /**
     * Render [text] into [outputPath] as a multi-page PDF.
     * Returns true on success (non-blank input, page added, document saved).
     */
    fun convert(text: String, outputPath: String): Boolean {
        val normalized = text.replace("\r\n", "\n")
        if (normalized.isBlank()) return false

        val docHandle = NativePdfBridge.nativeCreateEmptyDocument()
        if (docHandle == 0L) return false

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = FONT_SIZE
        }
        val contentWidth = PAGE_WIDTH - 2 * MARGIN_PX
        val maxLinesPerPage = ((PAGE_HEIGHT - 2 * MARGIN_PX) / LINE_HEIGHT).toInt()

        val wrapped = wrapLines(normalized, paint, contentWidth)
        var allOk = true
        var pagesAdded = 0
        var index = 0

        while (index < wrapped.size) {
            val bitmap = Bitmap.createBitmap(PAGE_WIDTH, PAGE_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            var y = MARGIN_PX + FONT_SIZE
            val end = minOf(index + maxLinesPerPage, wrapped.size)
            for (i in index until end) {
                canvas.drawText(wrapped[i], MARGIN_PX.toFloat(), y, paint)
                y += LINE_HEIGHT
            }

            val pixels = ByteArray(PAGE_WIDTH * PAGE_HEIGHT * 4)
            val buf = ByteBuffer.allocate(PAGE_WIDTH * PAGE_HEIGHT * 4)
            bitmap.copyPixelsToBuffer(buf)
            buf.rewind()
            buf.get(pixels)
            bitmap.recycle()

            if (!NativePdfBridge.nativeAddPageFromImage(docHandle, PAGE_WIDTH, PAGE_HEIGHT, pixels)) {
                allOk = false
            } else {
                pagesAdded++
            }
            index = end
        }

        return if (allOk && pagesAdded > 0) {
            NativePdfBridge.nativeSaveNewDocument(docHandle, outputPath)
        } else {
            NativePdfBridge.nativeCloseDocument(docHandle)
            false
        }
    }

    /** Wrap [text] into lines that fit [maxWidth] px, hard-splitting over-wide words. */
    private fun wrapLines(text: String, paint: Paint, maxWidth: Int): List<String> {
        val result = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            if (paragraph.isEmpty()) {
                result.add("")
                continue
            }
            var current = StringBuilder()
            for (word in paragraph.split(" ")) {
                if (paint.measureText(word) > maxWidth) {
                    // A single word wider than the page — split it across lines.
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current = StringBuilder()
                    }
                    var remainder = word
                    while (remainder.isNotEmpty()) {
                        var cut = remainder.length
                        while (cut > 0 && paint.measureText(remainder.substring(0, cut)) > maxWidth) cut--
                        if (cut == 0) cut = 1
                        result.add(remainder.substring(0, cut))
                        remainder = remainder.substring(cut)
                    }
                    continue
                }
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    result.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        // Drop trailing blank entries so a document ending in newlines
        // doesn't produce empty pages.
        while (result.isNotEmpty() && result.last().isEmpty()) {
            result.removeAt(result.lastIndex)
        }
        return result
    }
}
