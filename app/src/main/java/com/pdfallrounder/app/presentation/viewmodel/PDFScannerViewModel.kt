package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.ml.DocumentProcessor
import com.pdfallrounder.app.data.ml.EdgeDetector
import com.pdfallrounder.app.data.document.ScanFilter
import com.pdfallrounder.app.data.document.ScanFilterUtil
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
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
    val processor: DocumentProcessor? get() = documentProcessor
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

    /** OCR results per page. */
    private val pageOcrResults = mutableListOf<Text>()

    /** OCR text accumulated from all captured pages. */
    private val _accumulatedText = StringBuilder()
    
    /** OCR text from the most recent frame. */
    private val _latestOcrText = MutableStateFlow("")
    val latestOcrText: StateFlow<String> = _latestOcrText.asStateFlow()

    private var latestOcrResult: Text? = null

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

    // ── Undo / Redo stack ──
    /** Entry representing a removed page that can be undone. */
    private data class RemovedPage(val bitmap: Bitmap, val index: Int)

    private val undoStack = mutableListOf<RemovedPage>()
    private val redoStack = mutableListOf<RemovedPage>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private fun refreshUndoRedoState() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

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
                try {
                    val edgeBitmap = edgeDetector?.detectEdges(bitmap)
                    if (edgeBitmap != null) {
                        try {
                            val corners = documentProcessor?.findDocumentCorners(edgeBitmap)
                            if (corners != null) {
                                val scaleX = imageProxy.width.toFloat() / 256f
                                val scaleY = imageProxy.height.toFloat() / 256f
                                _detectedCorners.value = corners.map {
                                    PointF(it.x * scaleX, it.y * scaleY)
                                }
                            } else {
                                _detectedCorners.value = fallbackCorners(bitmap)
                            }
                        } finally {
                            if (!edgeBitmap.isRecycled) edgeBitmap.recycle()
                        }
                    } else {
                        // ML model failed — use simple fallback corners
                        _detectedCorners.value = fallbackCorners(bitmap)
                    }
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }

        // 2. OCR Logic
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        recognizer.process(inputImage)
            .addOnSuccessListener { result ->
                _latestOcrText.value = result.text
                latestOcrResult = result
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    /** Fallback corners when ML edge detection fails — uses image bounds with 5% inset. */
    private fun fallbackCorners(bitmap: Bitmap): List<PointF> {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val inset = 0.05f
        return listOf(
            PointF(w * inset, h * inset),
            PointF(w * (1 - inset), h * inset),
            PointF(w * (1 - inset), h * (1 - inset)),
            PointF(w * inset, h * (1 - inset))
        )
    }

    private fun imageToBitmap(image: ImageProxy): Bitmap? {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        // Apply EXIF rotation so edge detection sees the correct orientation
        val rotation = image.imageInfo.rotationDegrees
        return if (rotation != 0) {
            val matrix = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            // Recycle the original bitmap if createBitmap produced a new instance
            if (rotated !== bitmap && !bitmap.isRecycled) bitmap.recycle()
            rotated
        } else {
            bitmap
        }
    }

    /** Capture the current frame (with the active filter applied) and add it to the page list. */
    fun capturePage(bitmap: Bitmap, ocrText: String) {
        viewModelScope.launch {
            _isCapturing.value = true

            // 1. Perspective Crop (if corners detected)
            val corners = _detectedCorners.value
            val cropped = if (corners.size == 4) {
                withContext(ioDispatcher) {
                    // Corners are in imageProxy coords. We need to ensure they match 'bitmap' scale.
                    // If 'bitmap' is from the same frame as the latest corners, it should be fine.
                    documentProcessor?.cropDocument(bitmap, corners) ?: bitmap
                }
            } else {
                bitmap
            }

            // 2. Enhancement — use OpenCV pipeline when available,
            //    fall back to ColorMatrix-based ScanFilterUtil otherwise
            val processed = withContext(ioDispatcher) {
                if (documentProcessor != null) {
                    val mode = when (_activeFilter.value) {
                        ScanFilter.ENHANCE -> DocumentProcessor.EnhancementMode.BRIGHTEN
                        ScanFilter.BNW -> DocumentProcessor.EnhancementMode.BINARIZATION
                        else -> DocumentProcessor.EnhancementMode.ORIGINAL
                    }
                    documentProcessor.enhanceImage(cropped, mode)
                } else {
                    // Pure-Compose fallback (no OpenCV required)
                    ScanFilterUtil.apply(cropped, _activeFilter.value)
                }
            }
            
            _capturedPages.value = _capturedPages.value + processed
            latestOcrResult?.let { pageOcrResults.add(it) }
            
            if (ocrText.isNotBlank()) {
                _accumulatedText.append(ocrText).append("\n\n")
            }
            
            _statusMessage.value = "Page ${_capturedPages.value.size} captured"
            _isCapturing.value = false
        }
    }

    /** Add an interactively cropped and enhanced page to the scanned session. */
    fun addCroppedPage(processedBitmap: Bitmap, ocrText: String) {
        _capturedPages.value = _capturedPages.value + processedBitmap
        latestOcrResult?.let { pageOcrResults.add(it) }
        if (ocrText.isNotBlank()) {
            _accumulatedText.append(ocrText).append("\n\n")
        }
        _statusMessage.value = "Page ${_capturedPages.value.size} added"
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

    /** Remove a captured page by index (can be undone). */
    fun removePage(index: Int) {
        val current = _capturedPages.value.toMutableList()
        if (index in current.indices) {
            val removed = current.removeAt(index)
            _capturedPages.value = current
            // Push to undo stack — do NOT recycle (user may undo)
            undoStack.add(RemovedPage(removed, index))
            // New action invalidates the redo stack
            redoStack.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
            redoStack.clear()
            refreshUndoRedoState()
            _statusMessage.value = "Page ${index + 1} removed"
        }
    }

    /** Undo the last page removal — restores the page at its original position. */
    fun undoRemove() {
        if (undoStack.isEmpty()) return
        val entry = undoStack.removeAt(undoStack.lastIndex)
        val current = _capturedPages.value.toMutableList()
        val insertAt = entry.index.coerceAtMost(current.size)
        current.add(insertAt, entry.bitmap)
        _capturedPages.value = current
        // Push to redo stack
        redoStack.add(entry)
        refreshUndoRedoState()
        _statusMessage.value = "Page restored"
    }

    /** Redo the last undone removal. */
    fun redoRemove() {
        if (redoStack.isEmpty()) return
        val entry = redoStack.removeAt(redoStack.lastIndex)
        val current = _capturedPages.value.toMutableList()
        if (entry.index in current.indices) {
            current.removeAt(entry.index)
            _capturedPages.value = current
            undoStack.add(entry)
            refreshUndoRedoState()
            _statusMessage.value = "Page removed again"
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
     * Returns the accumulated text if successful, or null on failure.
     */
    suspend fun saveAsPdfAndGetText(outputPath: String): String? = withContext(Dispatchers.IO) {
        val pages = _capturedPages.value
        if (pages.isEmpty()) return@withContext null

        val docHandle = NativePdfBridge.nativeCreateEmptyDocument()
        if (docHandle == 0L) return@withContext null

        var allOk = true
        for (i in pages.indices) {
            val bitmap = pages[i]
            val w = bitmap.width
            val h = bitmap.height
            val pixels = ByteArray(w * h * 4)
            val buf = java.nio.ByteBuffer.allocate(w * h * 4)
            bitmap.copyPixelsToBuffer(buf)
            buf.rewind()
            buf.get(pixels)

            val ok = NativePdfBridge.nativeAddPageFromImage(docHandle, w, h, pixels)
            if (ok) {
                // Add OCR layer (invisible text)
                if (i < pageOcrResults.size) {
                    val ocrResult = pageOcrResults[i]
                    for (block in ocrResult.textBlocks) {
                        for (line in block.lines) {
                            val rect = line.boundingBox ?: continue
                            // Scale rect from imageProxy (or original bitmap) to PDF points (72 DPI)
                            // PDFium uses points. Default page size from nativeAddPageFromImage 
                            // usually matches image dimensions or is scaled.
                            // Assuming 1:1 for now if not specified otherwise in native bridge.
                            // nativeInsertText(doc, pageIndex, text, x, y, size, color)
                            // We use color with 0 alpha for invisible text.
                            NativePdfBridge.nativeInsertText(
                                docHandle, i, line.text, 
                                rect.left.toFloat(), h - rect.bottom.toFloat(), 
                                line.elements.firstOrNull()?.boundingBox?.height()?.toFloat() ?: 12f,
                                0x00000000 // Transparent
                            )
                        }
                    }
                }
            } else {
                android.util.Log.w("ScannerVM", "Failed to add page $i")
                allOk = false
            }
        }

        val saved = NativePdfBridge.nativeSaveNewDocument(docHandle, outputPath)
        if (saved && allOk) _accumulatedText.toString() else null
    }

    /** Clear all captured pages. */
    fun clearPages() {
        val old = _capturedPages.value
        _capturedPages.value = emptyList()
        old.forEach { if (!it.isRecycled) it.recycle() }
        // Recycle any bitmaps still held in the undo/redo stacks
        undoStack.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        undoStack.clear()
        redoStack.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        redoStack.clear()
        refreshUndoRedoState()
        pageOcrResults.clear()
        _accumulatedText.clear()
        _latestOcrText.value = ""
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
