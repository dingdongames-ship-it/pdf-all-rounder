package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pdfallrounder.app.native.PDFBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * State for the document scanner camera flow.
 * Captures images, runs OCR, and assembles a multi-page PDF.
 */
class PDFScannerViewModel : ViewModel() {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Captured page bitmaps ready for PDF assembly. */
    private val _capturedPages = MutableStateFlow<List<Bitmap>>(emptyList())
    val capturedPages: StateFlow<List<Bitmap>> = _capturedPages.asStateFlow()

    /** OCR text from the most recent frame. */
    private val _latestOcrText = MutableStateFlow("")
    val latestOcrText: StateFlow<String> = _latestOcrText.asStateFlow()

    /** Whether a capture is in progress. */
    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    /** Status message for the UI overlay. */
    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    /** Run OCR on a camera frame. Called from the analysis loop. */
    fun analyzeFrame(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        recognizer.process(inputImage)
            .addOnSuccessListener { result ->
                _latestOcrText.value = result.text
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    /** Capture the current frame and add it to the page list. */
    fun capturePage(bitmap: Bitmap) {
        viewModelScope.launch {
            _isCapturing.value = true
            _capturedPages.value = _capturedPages.value + bitmap
            _statusMessage.value = "Page ${_capturedPages.value.size} captured"
            _isCapturing.value = false
        }
    }

    /** Remove a captured page by index. */
    fun removePage(index: Int) {
        val current = _capturedPages.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            _capturedPages.value = current
        }
    }

    /** Reorder pages (simple move-to-front for now). */
    fun movePageToFront(index: Int) {
        val current = _capturedPages.value.toMutableList()
        if (index in current.indices && index > 0) {
            val item = current.removeAt(index)
            current.add(0, item)
            _capturedPages.value = current
        }
    }

    /**
     * Assemble all captured pages into a single PDF and save to [outputPath].
     * Returns true on success.
     */
    suspend fun saveAsPdf(outputPath: String): Boolean = withContext(Dispatchers.IO) {
        val pages = _capturedPages.value
        if (pages.isEmpty()) return@withContext false

        // PDFium is already initialised by PDFRenderer at app startup
        val docHandle = PDFBridge.nativeCreateEmptyDocument()
        if (docHandle == 0L) return@withContext false

        var allOk = true
        for (bitmap in pages) {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = ByteArray(w * h * 4)
            val buf = java.nio.ByteBuffer.allocate(w * h * 4)
            bitmap.copyPixelsToBuffer(buf)
            buf.rewind()
            buf.get(pixels)

            val ok = PDFBridge.nativeAddPageFromImage(docHandle, w, h, pixels)
            if (!ok) {
                android.util.Log.w("ScannerVM", "Failed to add page")
                allOk = false
            }
            bitmap.recycle()
        }

        val saved = PDFBridge.nativeSaveNewDocument(docHandle, outputPath)
        saved && allOk
    }

    /** Clear all captured pages. */
    fun clearPages() {
        _capturedPages.value = emptyList()
        _statusMessage.value = ""
    }

    override fun onCleared() {
        super.onCleared()
        recognizer.close()
    }
}
