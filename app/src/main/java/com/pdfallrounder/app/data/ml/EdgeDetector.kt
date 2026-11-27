package com.pdfallrounder.app.data.ml

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Document edge detection with classical computer vision (OpenCV, Apache-2.0):
 * grayscale → Gaussian blur → Canny → dilation. Produces a 256×256 edge map in which white
 * pixels are edges; [DocumentProcessor.findDocumentCorners] then picks the largest
 * quadrilateral.
 *
 * This replaces a bundled "HED-lite" TensorFlow Lite model whose origin and licence could
 * not be established (see docs/DEPENDENCY_AND_LICENSE_AUDIT.md). No model file is needed.
 */
class EdgeDetector(@Suppress("UNUSED_PARAMETER") context: Context) {

    private companion object {
        private const val TAG = "EdgeDetector"
        private const val INPUT_SIZE = 256
    }

    private val ready: Boolean = try {
        OpenCVLoader.initLocal()
    } catch (e: Throwable) {
        Log.w(TAG, "OpenCV unavailable: ${e.javaClass.simpleName}")
        false
    }

    /**
     * Detect edges in [bitmap]. Returns a 256×256 ARGB bitmap where white pixels are edges,
     * or null if OpenCV is unavailable or the frame could not be processed.
     */
    fun detectEdges(bitmap: Bitmap): Bitmap? {
        if (!ready) return null
        val scaled = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val rgba = Mat()
        val gray = Mat()
        val edges = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        return try {
            Utils.bitmapToMat(scaled, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(gray, edges, 50.0, 150.0)
            // Close small gaps so the page outline forms one contour.
            Imgproc.dilate(edges, edges, kernel)
            Imgproc.cvtColor(edges, rgba, Imgproc.COLOR_GRAY2RGBA)
            val out = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
            Utils.matToBitmap(rgba, out)
            out
        } catch (e: Exception) {
            Log.w(TAG, "Edge detection failed: ${e.javaClass.simpleName}")
            null
        } finally {
            rgba.release(); gray.release(); edges.release(); kernel.release()
            if (scaled != bitmap) scaled.recycle()
        }
    }

    fun close() { /* nothing to release */ }
}
