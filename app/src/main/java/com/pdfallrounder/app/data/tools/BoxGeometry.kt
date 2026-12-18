package com.pdfallrounder.app.data.tools

import android.graphics.Rect
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Unrotated PDF user space (origin bottom-left, y up), points. */
data class PdfBox(val left: Float, val bottom: Float, val right: Float, val top: Float)

/** Fractions 0..1 of the page as displayed (rotation applied), origin top-left, y down. */
data class ViewBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

object BoxGeometry {

    private fun normRot(rotationDeg: Int): Int {
        require(rotationDeg % 90 == 0) { "rotation must be a multiple of 90: $rotationDeg" }
        return ((rotationDeg % 360) + 360) % 360
    }

    // Displayed fraction (u right, v down) -> PDF point. W/H are unrotated size; rotation is clockwise.
    private fun toPdf(u: Float, v: Float, w: Float, h: Float, rot: Int): Pair<Float, Float> = when (rot) {
        0 -> (u * w) to (h - v * h)
        90 -> (v * w) to (u * h)
        180 -> (w - u * w) to (v * h)
        else -> (w - v * w) to (h - u * h)
    }

    // PDF point -> displayed fraction (u, v).
    private fun toView(x: Float, y: Float, w: Float, h: Float, rot: Int): Pair<Float, Float> = when (rot) {
        0 -> (x / w) to ((h - y) / h)
        90 -> (y / h) to (x / w)
        180 -> ((w - x) / w) to (y / h)
        else -> ((h - y) / h) to ((w - x) / w)
    }

    fun viewToPdf(box: ViewBox, pageWidthPt: Float, pageHeightPt: Float, rotationDeg: Int): PdfBox {
        val rot = normRot(rotationDeg)
        val (x1, y1) = toPdf(box.left, box.top, pageWidthPt, pageHeightPt, rot)
        val (x2, y2) = toPdf(box.right, box.bottom, pageWidthPt, pageHeightPt, rot)
        return PdfBox(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
    }

    fun pdfToBitmapRect(
        box: PdfBox,
        pageWidthPt: Float,
        pageHeightPt: Float,
        rotationDeg: Int,
        bitmapW: Int,
        bitmapH: Int,
    ): Rect {
        val rot = normRot(rotationDeg)
        val (u1, v1) = toView(box.left, box.bottom, pageWidthPt, pageHeightPt, rot)
        val (u2, v2) = toView(box.right, box.top, pageWidthPt, pageHeightPt, rot)
        val l = floor(min(u1, u2) * bitmapW).toInt().coerceIn(0, bitmapW)
        val r = ceil(max(u1, u2) * bitmapW).toInt().coerceIn(0, bitmapW)
        val t = floor(min(v1, v2) * bitmapH).toInt().coerceIn(0, bitmapH)
        val b = ceil(max(v1, v2) * bitmapH).toInt().coerceIn(0, bitmapH)
        return Rect(l, t, r, b)
    }

    fun renderSize(
        pageWidthPt: Float,
        pageHeightPt: Float,
        rotationDeg: Int,
        dpi: Int = 200,
        maxSide: Int = 4000,
    ): Pair<Int, Int> {
        val rot = normRot(rotationDeg)
        val dw = if (rot % 180 == 0) pageWidthPt else pageHeightPt
        val dh = if (rot % 180 == 0) pageHeightPt else pageWidthPt
        var scale = dpi / 72f
        val longest = max(dw, dh) * scale
        if (longest > maxSide) scale *= maxSide / longest
        val w = max(1, (dw * scale).roundToInt()).coerceAtMost(maxSide)
        val h = max(1, (dh * scale).roundToInt()).coerceAtMost(maxSide)
        return w to h
    }

    fun contentBounds(
        argb: IntArray,
        width: Int,
        height: Int,
        threshold: Int = 245,
        paddingFraction: Float = 0.02f,
    ): ViewBox? {
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val p = argb[row + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r < threshold || g < threshold || b < threshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return null
        val pad = paddingFraction
        return ViewBox(
            (minX.toFloat() / width - pad).coerceIn(0f, 1f),
            (minY.toFloat() / height - pad).coerceIn(0f, 1f),
            ((maxX + 1).toFloat() / width + pad).coerceIn(0f, 1f),
            ((maxY + 1).toFloat() / height + pad).coerceIn(0f, 1f),
        )
    }
}
