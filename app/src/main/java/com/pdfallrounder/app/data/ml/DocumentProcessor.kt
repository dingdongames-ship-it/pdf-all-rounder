package com.pdfallrounder.app.data.ml

import android.graphics.Bitmap
import android.graphics.PointF
import android.util.Log
import com.pdfallrounder.app.native.NativeLibLoader
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import java.util.ArrayList

class DocumentProcessor {

    init {
        NativeLibLoader.load()
        // OpenCV's Java wrapper (Utils.bitmapToMat / Imgproc.*) requires its
        // natives to be registered via the loader before any call is made.
        if (!OpenCVLoader.initLocal()) {
            Log.w(TAG, "OpenCV initialization failed — document enhancement unavailable")
        }
    }

    private companion object {
        private const val TAG = "DocumentProcessor"
    }

    /**
     * Performs perspective transformation to "flatten" the document.
     * @param corners 4 points representing the corners of the document in the bitmap.
     */
    fun cropDocument(bitmap: Bitmap, corners: List<PointF>): Bitmap {
        val srcMat = Mat()
        Utils.bitmapToMat(bitmap, srcMat)

        // 1. Sort corners (Top-Left, Top-Right, Bottom-Right, Bottom-Left)
        val sortedCorners = sortCorners(corners)
        
        val srcPoints = MatOfPoint2f(
            Point(sortedCorners[0].x.toDouble(), sortedCorners[0].y.toDouble()),
            Point(sortedCorners[1].x.toDouble(), sortedCorners[1].y.toDouble()),
            Point(sortedCorners[2].x.toDouble(), sortedCorners[2].y.toDouble()),
            Point(sortedCorners[3].x.toDouble(), sortedCorners[3].y.toDouble())
        )

        // 2. Calculate destination dimensions
        val widthA = Math.sqrt(Math.pow(sortedCorners[2].x - sortedCorners[3].x.toDouble(), 2.0) + Math.pow(sortedCorners[2].y - sortedCorners[3].y.toDouble(), 2.0))
        val widthB = Math.sqrt(Math.pow(sortedCorners[1].x - sortedCorners[0].x.toDouble(), 2.0) + Math.pow(sortedCorners[1].y - sortedCorners[0].y.toDouble(), 2.0))
        val maxWidth = Math.max(widthA, widthB).toInt()

        val heightA = Math.sqrt(Math.pow(sortedCorners[1].x - sortedCorners[2].x.toDouble(), 2.0) + Math.pow(sortedCorners[1].y - sortedCorners[2].y.toDouble(), 2.0))
        val heightB = Math.sqrt(Math.pow(sortedCorners[0].x - sortedCorners[3].x.toDouble(), 2.0) + Math.pow(sortedCorners[0].y - sortedCorners[3].y.toDouble(), 2.0))
        val maxHeight = Math.max(heightA, heightB).toInt()

        val dstPoints = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(maxWidth.toDouble(), 0.0),
            Point(maxWidth.toDouble(), maxHeight.toDouble()),
            Point(0.0, maxHeight.toDouble())
        )

        // 3. Apply Transform
        val transform = Imgproc.getPerspectiveTransform(srcPoints, dstPoints)
        val dstMat = Mat(maxHeight, maxWidth, srcMat.type())
        Imgproc.warpPerspective(srcMat, dstMat, transform, Size(maxWidth.toDouble(), maxHeight.toDouble()))

        val resultBitmap = Bitmap.createBitmap(maxWidth, maxHeight, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(dstMat, resultBitmap)

        // Release all native allocations (including the corner point mats)
        srcPoints.release()
        dstPoints.release()
        srcMat.release()
        dstMat.release()
        transform.release()

        return resultBitmap
    }

    /**
     * Enhance image for better OCR and readability.
     */
    fun enhanceImage(bitmap: Bitmap, mode: EnhancementMode): Bitmap {
        val mat = Mat()
        Utils.bitmapToMat(bitmap, mat)
        
        when (mode) {
            EnhancementMode.GRAYSCALE -> {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGB2GRAY)
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_GRAY2RGB)
            }
            EnhancementMode.BINARIZATION -> {
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGB2GRAY)
                Imgproc.adaptiveThreshold(mat, mat, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, 11, 2.0)
                Imgproc.cvtColor(mat, mat, Imgproc.COLOR_GRAY2RGB)
            }
            EnhancementMode.BRIGHTEN -> {
                mat.convertTo(mat, -1, 1.2, 10.0)
            }
            EnhancementMode.ORIGINAL -> {}
        }
        
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(mat, result)
        mat.release()
        return result
    }

    private fun sortCorners(corners: List<PointF>): List<PointF> {
        val sorted = corners.sortedBy { it.y }
        val top = sorted.take(2).sortedBy { it.x }
        val bottom = sorted.takeLast(2).sortedByDescending { it.x }
        return listOf(top[0], top[1], bottom[0], bottom[1])
    }

    enum class EnhancementMode { ORIGINAL, GRAYSCALE, BINARIZATION, BRIGHTEN }
}
