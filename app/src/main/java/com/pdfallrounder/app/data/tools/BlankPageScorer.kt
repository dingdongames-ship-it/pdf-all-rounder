package com.pdfallrounder.app.data.tools

/** Pure scoring rules for deciding whether a rendered page is blank. */
object BlankPageScorer {
    private const val MIN_RATIO = 0.001f
    private const val MAX_RATIO = 0.02f

    /** Share of pixels where any of R, G, B is below [threshold]. */
    fun darkPixelRatio(argb: IntArray, threshold: Int = 240): Float {
        if (argb.isEmpty()) return 0f
        var dark = 0
        for (p in argb) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            if (r < threshold || g < threshold || b < threshold) dark++
        }
        return dark.toFloat() / argb.size
    }

    /** A page with any text is never blank; otherwise it is blank when the dark ratio is within the allowance. */
    fun isBlank(textCharCount: Int, darkRatio: Float, sensitivity: Float): Boolean =
        textCharCount == 0 && darkRatio <= ratioForSensitivity(sensitivity)

    /** Maps sensitivity 0..1 linearly to the allowed dark-pixel ratio 0.001..0.02. */
    fun ratioForSensitivity(sensitivity: Float): Float =
        MIN_RATIO + sensitivity.coerceIn(0f, 1f) * (MAX_RATIO - MIN_RATIO)
}
