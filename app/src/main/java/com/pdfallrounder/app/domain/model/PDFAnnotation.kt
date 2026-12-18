package com.pdfallrounder.app.domain.model

import android.graphics.Path
import android.graphics.RectF

/**
 * An annotation applied to a single PDF page.
 * Stored in-memory only — not written to the PDF stream until Save.
 */
sealed class PDFAnnotation {

    abstract val id: Long
    abstract val pageIndex: Int

    /**
     * Freehand drawing stroke captured from touch events.
     */
    data class PathStroke(
        override val id: Long,
        override val pageIndex: Int,
        val color: Int = 0xFF000000.toInt(),
        val strokeWidthPx: Float = 4f,
        val points: List<Pair<Float, Float>> = emptyList()
    ) : PDFAnnotation() {
    /** Lazily built Android [Path] for Canvas rendering. */
    val path: Path by lazy {
            Path().apply {
                points.forEachIndexed { i, (x, y) ->
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
        }
    }

    /**
     * Text label placed at a specific coordinate.
     */
    data class TextBox(
        override val id: Long,
        override val pageIndex: Int,
        val x: Float,
        val y: Float,
        val text: String = "",
        val color: Int = 0xFF000000.toInt(),
        val fontSizePx: Float = 24f
    ) : PDFAnnotation()

    /**
     * Highlight rectangle — semi-transparent fill.
     */
    data class Highlight(
        override val id: Long,
        override val pageIndex: Int,
        val rect: RectF,
        val color: Int = 0x40FFFF00,  // semi-transparent yellow
        val borderColor: Int = 0xFFFFD700.toInt()
    ) : PDFAnnotation()

    /**
     * Underline — a thin line drawn just below the text baseline.
     */
    data class Underline(
        override val id: Long,
        override val pageIndex: Int,
        val rect: RectF,
        val color: Int = 0xFFFF0000.toInt(),
        val strokeWidthPx: Float = 3f
    ) : PDFAnnotation()

    /**
     * Strikethrough — a thin line drawn through the middle of the text.
     */
    data class Strikethrough(
        override val id: Long,
        override val pageIndex: Int,
        val rect: RectF,
        val color: Int = 0xFFFF0000.toInt(),
        val strokeWidthPx: Float = 3f
    ) : PDFAnnotation()

    /**
     * Watermark — semi-transparent text stamped diagonally across the page.
     */
    data class Watermark(
        override val id: Long,
        override val pageIndex: Int,
        val text: String = "DRAFT",
        val color: Int = 0x20CCCCCC,
        val fontSizePx: Float = 48f,
        val rotationDegrees: Float = -45f,
        /** Center X in PDF points. If 0, defaults to page center. */
        val centerX: Float = 0f,
        /** Center Y in PDF points. If 0, defaults to page center. */
        val centerY: Float = 0f
    ) : PDFAnnotation()

    /**
     * Image annotation — placed and scaled within a rectangle.
     */
    data class Image(
        override val id: Long,
        override val pageIndex: Int,
        val bitmap: android.graphics.Bitmap,
        val rect: RectF,
        /** Opacity from 0f (invisible) to 1f (fully opaque). */
        val alpha: Float = 1f
    ) : PDFAnnotation()

}
