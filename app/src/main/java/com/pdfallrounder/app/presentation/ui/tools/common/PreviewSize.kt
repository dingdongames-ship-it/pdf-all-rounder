package com.pdfallrounder.app.presentation.ui.tools.common

/** Longest side of a tool's on-screen page preview; only the current page is rendered. */
const val PREVIEW_MAX_SIDE_PX = 1080

/**
 * Pixel size for a preview of a [w] x [h] page whose longest side is [maxSide], so a very tall or
 * very wide page can't ask for a huge bitmap. Each side is at least 1.
 */
fun previewSize(w: Int, h: Int, maxSide: Int = PREVIEW_MAX_SIDE_PX): Pair<Int, Int> {
    val scale = maxSide.toFloat() / maxOf(w, h)
    return (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
}
