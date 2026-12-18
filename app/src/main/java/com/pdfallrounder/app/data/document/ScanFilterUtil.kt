package com.pdfallrounder.app.data.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint

/** Enhancement presets applied to scanned page photos before PDF assembly. */
enum class ScanFilter(val label: String) {
    NONE("None"),
    ENHANCE("Enhance"),
    SHADOW("Shadow Fix"),
    BNW("B&W"),
    GRAYSCALE("Grayscale")
}

/**
 * On-device image enhancement for scanner captures using [ColorMatrix] filters —
 * no external libraries, instant on low-end devices.
 */
object ScanFilterUtil {

    /** Apply [filter] to [source], returning a new bitmap (source untouched). */
    fun apply(source: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.NONE) return source
        val matrix = ColorMatrix()
        when (filter) {
            ScanFilter.ENHANCE -> {
                // Brighten + moderate contrast boost
                matrix.set(
                    floatArrayOf(
                        1.15f, 0f, 0f, 0f, 12f,
                        0f, 1.15f, 0f, 0f, 12f,
                        0f, 0f, 1.15f, 0f, 12f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            ScanFilter.SHADOW -> {
                // Higher contrast pulls out dark shadows + slight brightening
                matrix.set(
                    floatArrayOf(
                        1.45f, 0f, 0f, 0f, 18f,
                        0f, 1.45f, 0f, 0f, 18f,
                        0f, 0f, 1.45f, 0f, 18f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            ScanFilter.BNW -> {
                // Desaturate (luminance) then raise contrast
                val sat = ColorMatrix(
                    floatArrayOf(
                        0.299f, 0.587f, 0.114f, 0f, 0f,
                        0.299f, 0.587f, 0.114f, 0f, 0f,
                        0.299f, 0.587f, 0.114f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.4f, 0f, 0f, 0f, -20f,
                        0f, 1.4f, 0f, 0f, -20f,
                        0f, 0f, 1.4f, 0f, -20f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                // postConcat(X) makes X the INNER transform, so desaturation is
                // applied first, then contrast — the intended pipeline.
                matrix.postConcat(contrast)
                matrix.postConcat(sat)
            }
            ScanFilter.GRAYSCALE -> {
                matrix.setSaturation(0f)
            }
            // NONE is handled by the early return above; kept for exhaustiveness
            ScanFilter.NONE -> {}
        }

        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(matrix)
            isAntiAlias = true
        }
        return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).also { out ->
            Canvas(out).drawBitmap(source, 0f, 0f, paint)
        }
    }
}
