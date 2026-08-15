package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.ml.DocumentProcessor
import com.pdfallrounder.app.data.ml.EdgeDetector
import com.pdfallrounder.app.data.document.ScanFilter
import com.pdfallrounder.app.data.document.ScanFilterUtil
import com.pdfallrounder.app.native.PDFBridge
import kotlinx.coroutines.CoroutineDispatcher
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
class PDFScannerViewModel(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    // Both processor and detector are guarded with isReady so unit tests (no
    // Application instance / no loadable native libs) can construct the ViewModel;
    // in production they are created as before. The enhancement call sites fall
    // back to the raw bitmap when the native path is unavailable.
    private val documentProcessor: DocumentProcessor? =
        if (PDFAllRounderApp.isReady && !PDFAllRounderApp.isRobolectric) DocumentProcessor() else null
    private val edgeDetector: EdgeDetector? =
        if (PDFAllRounderApp.isReady && !PDFAllRounderApp.isRobolectric) EdgeDetector(PDFAllRounderApp.instance) else null
    
    // ...
    // only initialized when OCR is first used (analyzeFrame). The delegate
    // is kept so onCleared can check initialization (Lazy.isInitialized()).
    private val recognizerDelegate = lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val recognizer: TextRecognizer by recognizerDelegate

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

    private val _detectedCorners = MutableStateFlow<List<PointF>>(emptyList())
    val detectedCorners: StateFlow<List<PointF>> = _detectedCorners.asStateFlow()

    /** Currently active enhancement filter applied to captures. */
    private val _activeFilter = MutableStateFlow(ScanFilter.NONE)
    val activeFilter: StateFlow<ScanFilter> = _activeFilter.asStateFlow()

    /** Run OCR and Edge Detection on a camera frame. Called from the analysis loop. */
    @androidx.annotation.OptIn(markerClass = [androidx.camera.core.ExperimentalGetImage::class])
    fun analyzeFrame(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        
        // 1. Edge Detection (HED)
        viewModelScope.launch(ioDispatcher) {
            val bitmap = imageToBitmap(imageProxy)
            if (bitmap != null) {
                val edgeBitmap = edgeDetector?.detectEdges(bitmap)
                // In a full implementation, we'd use OpenCV to find the 4 largest corners
                // from the edge bitmap and update _detectedCorners.
                // For MVP, we'll keep the OCR logic.
            }
        }

        // 2. OCR Logic
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        recognizer.process(inputImage)
            .addOnSuccessListener { result ->
                _latestOcrText.value = result.text
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun imageToBitmap(image: ImageProxy): Bitmap? {
        val buffer = image.planes[0].buffer ?: return null
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    /** Capture the current frame (with the active filter applied) and add it to the page list. */
    fun capturePage(bitmap: Bitmap) {
        viewModelScope.launch {
            _isCapturing.value = true

            val mode = when (_activeFilter.value) {
                ScanFilter.ENHANCE -> DocumentProcessor.EnhancementMode.BRIGHTEN
                ScanFilter.BNW -> DocumentProcessor.EnhancementMode.BINARIZATION
                else -> DocumentProcessor.EnhancementMode.ORIGINAL
            }
            // Enhancement via OpenCV; falls back to the raw bitmap when the
            // native processor is unavailable (e.g. unit tests).
            val processed = withContext(ioDispatcher) {
                documentProcessor?.enhanceImage(bitmap, mode) ?: bitmap
            }
            
            _capturedPages.value = _capturedPages.value + processed
            _statusMessage.value = "Page ${_capturedPages.value.size} captured"
            _isCapturing.value = false
        }
    }

    /**
     * Switch the enhancement filter. Already-captured pages are reprocessed
     * with the new filter so thumbnails always preview the final output.
     */
    fun setFilter(filter: ScanFilter) {
        viewModelScope.launch {
            _activeFilter.value = filter
            _isCapturing.value = true
            val previous = _capturedPages.value
            val processed = withContext(ioDispatcher) {
                previous.map { ScanFilterUtil.apply(it, filter) }
            }
            _capturedPages.value = processed
            // Recycle only bitmaps that were actually replaced — the NONE filter
            // keeps the same instances, and recycling a bitmap still in the new
            // list would orphan it and crash the next Compose draw.
            val kept = processed.toSet()
            previous.filterNot { it in kept }
                .forEach { if (!it.isRecycled) it.recycle() }
            _isCapturing.value = false
        }
    }

    /** Remove a captured page by index. */
    fun removePage(index: Int) {
        val current = _capturedPages.value.toMutableList()
        if (index in current.indices) {
            val removed = current.removeAt(index)
            _capturedPages.value = current
            // No longer in state — safe to release the pixel buffer immediately
            // (the old list is dropped by the collector synchronously on Main).
            if (!removed.isRecycled) removed.recycle()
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
        val old = _capturedPages.value
        _capturedPages.value = emptyList()
        old.forEach { if (!it.isRecycled) it.recycle() }
        _statusMessage.value = ""
    }

    override fun onCleared() {
        super.onCleared()
        // Recycle any remaining captured pages — safe at teardown because no
        // Compose frame is drawing once the scanner screen is destroyed.
        _capturedPages.value.forEach { if (!it.isRecycled) it.recycle() }
        if (recognizerDelegate.isInitialized()) {
            recognizer.close()
        }
    }
}
