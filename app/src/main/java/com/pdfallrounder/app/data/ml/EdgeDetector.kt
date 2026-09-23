package com.pdfallrounder.app.data.ml

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

class EdgeDetector(context: Context) {

    private companion object {
        private const val TAG = "EdgeDetector"
        private const val INPUT_SIZE = 256
    }

    private var interpreter: Interpreter? = null
    private val modelPath = "models/hed_lite_model_quantize.tflite"

    init {
        try {
            val model = FileUtil.loadMappedFile(context, modelPath)
            val options = Interpreter.Options().apply {
                setNumThreads(4)
                // GPU delegate removed — LiteRT moved it to a separate artifact.
                // CPU inference is fast enough for the 256x256 HED-lite model.
            }
            interpreter = Interpreter(model, options)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load HED edge-detect model", e)
        }
    }

    /**
     * Detect edges in the given bitmap.
     * Returns a grayscale bitmap where white pixels represent edges.
     *
     * The bundled `hed_lite_model_quantize.tflite` is an INT8-quantized model,
     * so input is fed as planar RGB UINT8 and the raw UINT8 output is
     * dequantized using the output tensor's quantization parameters.
     */
    fun detectEdges(bitmap: Bitmap): Bitmap? {
        val interp = interpreter ?: return null
        val inputSize = INPUT_SIZE

        try {
            // 1. Scale input to the model's expected size (256x256)
            val scaled = Bitmap.createScaledBitmap(bitmap, inputSize, inputSize, true)

            // 2. Build planar RGB UINT8 input buffer
            val input = ByteBuffer.allocateDirect(inputSize * inputSize * 3)
                .order(ByteOrder.nativeOrder())
            val pixels = IntArray(inputSize * inputSize)
            scaled.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
            for (p in pixels) {
                input.put(((p shr 16) and 0xFF).toByte()) // R
                input.put(((p shr 8) and 0xFF).toByte())  // G
                input.put((p and 0xFF).toByte())          // B
            }
            input.rewind()

            // 3. Output: HED-lite emits a 1-channel edge-probability map (UINT8)
            val output = ByteBuffer.allocateDirect(inputSize * inputSize)
                .order(ByteOrder.nativeOrder())

            interp.run(input, output)
            output.rewind()

            // 4. Dequantize UINT8 -> [0,1] probability using tensor quantization params
            val qp = interp.getOutputTensor(0).quantizationParams()
            val scale = qp.scale
            val zeroPoint = qp.zeroPoint

            val edgeBitmap = Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
            val outPixels = IntArray(inputSize * inputSize)
            for (i in outPixels.indices) {
                val q = (output.get().toInt()) and 0xFF
                val prob = ((q - zeroPoint) * scale).coerceIn(0f, 1f)
                val gray = (prob * 255).toInt().coerceIn(0, 255)
                outPixels[i] = (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
            }
            edgeBitmap.setPixels(outPixels, 0, inputSize, 0, 0, inputSize, inputSize)

            if (scaled != bitmap) scaled.recycle()
            return edgeBitmap
        } catch (e: Exception) {
            Log.e(TAG, "Edge detection failed", e)
            return null
        }
    }

    /**
     * Phase 3: Detect edges and return the document boundary as an ordered
     * quadrilateral (4 corners: top-left, top-right, bottom-right, bottom-left).
     * Uses the edge map and finds the largest contour.
     *
     * @return FloatArray of 8 values [x0,y0, x1,y1, x2,y2, x3,y3] in input
     *         bitmap coordinates, or null if no document boundary found.
     */
    fun detectDocumentBoundary(bitmap: Bitmap): FloatArray? {
        val edgeMap = detectEdges(bitmap) ?: return null
        val w = edgeMap.width
        val h = edgeMap.height
        val pixels = IntArray(w * h)
        edgeMap.getPixels(pixels, 0, w, 0, 0, w, h)
        edgeMap.recycle()

        // Simple corner heuristic: find the bounding rect of high-edge pixels
        // (threshold 128) which approximates the document boundary
        var minX = w; var maxX = 0; var minY = h; var maxY = 0
        var found = false
        for (y in 0 until h step 2) { // skip every other row for speed
            for (x in 0 until w step 2) {
                val gray = pixels[y * w + x] and 0xFF
                if (gray > 128) {
                    found = true
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (!found) return null

        // Scale back to original bitmap coordinates
        val sx = bitmap.width.toFloat() / w
        val sy = bitmap.height.toFloat() / h
        return floatArrayOf(
            minX * sx, minY * sy,  // top-left
            maxX * sx, minY * sy,  // top-right
            maxX * sx, maxY * sy,  // bottom-right
            minX * sx, maxY * sy   // bottom-left
        )
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}
