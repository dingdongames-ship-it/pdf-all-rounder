package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.domain.model.PDFAnnotation
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.presentation.InAppReviewManager
import com.pdfallrounder.app.presentation.ui.editor.AnnotationOverlay
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * State for a PDF editing session.
 *
 * Annotations are held **in memory only** — they are drawn on an Android Canvas
 * overlay and are NOT written to the PDF byte stream until the user explicitly
 * triggers Save.
 *
 * Every 60 seconds with unsaved changes, annotations are auto-saved to a temp
 * JSON file in the app cache directory. On reopen, the user is prompted to restore.
 */
class PDFEditorViewModel : ViewModel() {

    private val renderer = PDFRenderer()

    // ── Document state ──

    private val _pageCount = MutableStateFlow(0)
    val pageCount: StateFlow<Int> = _pageCount.asStateFlow()

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _pageBitmap = MutableStateFlow<Bitmap?>(null)
    val pageBitmap: StateFlow<Bitmap?> = _pageBitmap.asStateFlow()

    private val _currentPageSize = MutableStateFlow(Pair(0, 0))
    val currentPageSize: StateFlow<Pair<Int, Int>> = _currentPageSize.asStateFlow()

    private val _isLoading = MutableStateFlow(value = false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // ── Annotation state ──

    private val annotationsByPage = mutableMapOf<Int, MutableList<PDFAnnotation>>()

    private val _currentPageAnnotations = MutableStateFlow<List<PDFAnnotation>>(emptyList())
    val currentPageAnnotations: StateFlow<List<PDFAnnotation>> = _currentPageAnnotations.asStateFlow()

    private var nextAnnotationId = 1L

    /** Whether the document is password-protected. */
    private val _needsPassword = MutableStateFlow(false)
    val needsPassword: StateFlow<Boolean> = _needsPassword.asStateFlow()

    private val _passwordError = MutableStateFlow<String?>(null)
    val passwordError: StateFlow<String?> = _passwordError.asStateFlow()

    /** Retry opening with a password in the editor. */
    fun retryWithPassword(password: String) {
        _passwordError.value = null
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = renderer.openWithPassword(currentDocumentPath, password)
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message ?: ""
                    if (msg.contains("error=4")) {
                        _passwordError.value = "Incorrect password. Try again."
                        return@launch
                    }
                    _needsPassword.value = false
                    return@launch
                }
                _needsPassword.value = false
                _passwordError.value = null
                afterDocumentOpened()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun cancelPassword() {
        _needsPassword.value = false
        _passwordError.value = null
        // Leave the editor in a blank state
    }

    /** Whether a password was used, allowing password removal on save. */
    private val _hasPassword = MutableStateFlow(false)
    val hasPassword: StateFlow<Boolean> = _hasPassword.asStateFlow()

    /** Save a copy WITHOUT password protection (removes encryption). */
    fun saveWithoutPassword(outputPath: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val docHandle = renderer.documentHandle
            if (docHandle == 0L) {
                withContext(Dispatchers.Main) { onResult(false) }
                return@launch
            }

            val result = withContext(Dispatchers.IO) {
                // First apply any pending annotations
                val applied = saveAnnotationsToDoc(docHandle)
                // Save — FPDF_SaveAsCopy automatically strips encryption
                applied && NativePdfBridge.nativeSaveCopy(docHandle, outputPath)
            }
            if (result) {
                _hasUnsavedChanges.value = false
                cancelAutoSave()
                deleteAutoSaveFile()
            }
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    /** Tracks whether there are unsaved annotation changes. */
    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    /** Auto-save timer job — runs every 60s when there are unsaved changes. */
    private var autoSaveJob: Job? = null

    /** The current document path (used as auto-save key). */
    private var currentDocumentPath: String = ""

    /** Signal to the UI that an auto-save restore is available. */
    private val _autoSaveRestoreAvailable = MutableStateFlow(false)
    val autoSaveRestoreAvailable: StateFlow<Boolean> = _autoSaveRestoreAvailable.asStateFlow()
    
    /** The path to the auto-save file, if one exists. */
    private var autoSaveFilePath: String = ""

    // ── Statistics state ──

    data class DocStatistics(
        val totalPages: Int = 0,
        val totalChars: Int = 0,
        val totalWords: Int = 0,
        val totalSentences: Int = 0,
        val fonts: List<Pair<String, Float>> = emptyList(),
        val pageSizes: List<Pair<Int, Int>> = emptyList(),
    )

    private val _statistics = MutableStateFlow<DocStatistics?>(null)
    val statistics: StateFlow<DocStatistics?> = _statistics.asStateFlow()

    /** Compute statistics across all pages. Called after document opens. */
    fun computeStatistics() {
        viewModelScope.launch {
            val docHandle = renderer.documentHandle
            val count = _pageCount.value
            if ((docHandle == 0L) || (count == 0)) return@launch

            val stats = withContext(Dispatchers.IO) {
                var totalChars = 0
                var totalWords = 0
                var totalSentences = 0
                val fontsSet = mutableMapOf<String, MutableList<Float>>()
                val sizes = mutableListOf<Pair<Int, Int>>()

                for (page in 0 until count) {
                    // Page size
                    val pgSize = renderer.getPageSize(page)
                    sizes.add(pgSize)

                    // Text statistics
                    val tp = NativePdfBridge.nativeLoadTextPage(docHandle, page)
                    if (tp != 0L) {
                        val text = NativePdfBridge.nativeGetPageText(tp)
                        if (text.isNotEmpty()) {
                            totalChars += text.length
                            totalWords += text.split(Regex("\\s+"))
                                .count { it.isNotBlank() }
                            totalSentences += text.split(Regex("[.!?]+"))
                                .count { it.isNotBlank() }
                        }
                        NativePdfBridge.nativeCloseTextPage(tp)
                    }

                    // Font info
                    val fontRaw = NativePdfBridge.nativeGetPageFonts(docHandle, page)
                    if (fontRaw.isNotEmpty()) {
                        for (i in fontRaw.indices step 2) {
                            val name = fontRaw[i]
                            val size = fontRaw.getOrNull(i + 1)?.toFloatOrNull() ?: 0f
                            fontsSet.getOrPut(name) { mutableListOf() }.add(size)
                        }
                    }
                }

                // Aggregate unique fonts (pick the most common size per font)
                val fontsAgg = fontsSet.asSequence().map { (name, sizesList) ->
                    val avgSize = sizesList.average().toFloat()
                    Pair(name, avgSize)
                }.sortedBy { it.first }

                DocStatistics(
                    totalPages = count,
                    totalChars = totalChars,
                    totalWords = totalWords,
                    totalSentences = totalSentences,
                    fonts = fontsAgg.toList(),
                    pageSizes = sizes,
                )
            }
            _statistics.value = stats
        }
    }

    // ── Thumbnail state ──

    private val _thumbnails = MutableStateFlow<List<Bitmap?>>(emptyList())
    val thumbnails: StateFlow<List<Bitmap?>> = _thumbnails.asStateFlow()

    /** LRU thumbnail cache — keeps at most 20 rendered thumbnails. */
    private val thumbnailCache = object : LinkedHashMap<Int, Bitmap>(20, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>): Boolean {
            if (size > 20) {
                eldest.value.recycle()
                return true
            }
            return false
        }
    }

    /** LRU Page Cache — keeps at most 5 full-res page bitmaps for instant flipping (spec 003). */
    private val pageBitmapCache = LruPageBitmapCache(capacity = 5)

    /** Preload generation token — each navigation abandons stale ±2 preparation (spec 003). */
    @Volatile
    private var preloadGeneration = 0

    /** Render thumbnails for all pages at ~100px wide. Call after document opens. */
    fun renderAllThumbnails() {
        viewModelScope.launch {
            val count = _pageCount.value
            if (count == 0) return@launch

            // Initialise list with nulls for all pages
            val list = MutableList<Bitmap?>(count) { null }
            _thumbnails.value = list

            for (page in 0 until count) {
                val cached = thumbnailCache[page]
                if (cached != null) {
                    list[page] = cached
                    continue
                }
                val size = withContext(Dispatchers.IO) { renderer.getPageSize(page) }
                if (size.first <= 0 || size.second <= 0) continue

                // Calculate dimensions: 100px wide, proportional height
                val thumbW = 100
                val thumbH = (size.second.toFloat() / size.first * thumbW).toInt().coerceAtLeast(50)

                val bmp = withContext(Dispatchers.IO) {
                    renderer.renderPage(page, thumbW, thumbH)
                }
                bmp?.let {
                    thumbnailCache[page] = it
                    list[page] = it
                }
            }
            _thumbnails.value = list.toList()
        }
    }

    // ── Tool state ──

    private val _toolMode = MutableStateFlow(AnnotationOverlay.ToolMode.NONE)
    val toolMode: StateFlow<AnnotationOverlay.ToolMode> = _toolMode.asStateFlow()

    private val _strokeColor = MutableStateFlow(0xFF0000FF.toInt())
    val strokeColor: StateFlow<Int> = _strokeColor.asStateFlow()

    private val _strokeWidth = MutableStateFlow(4f)
    val strokeWidth: StateFlow<Float> = _strokeWidth.asStateFlow()

    // ── Initialisation ──

    fun openDocument(path: String) {
        currentDocumentPath = path
        cancelAutoSave()
        _needsPassword.value = false
        _passwordError.value = null
        _hasPassword.value = false
        _hasUnsavedChanges.value = false
        annotationsByPage.clear()
        refreshAnnotations()

        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = renderer.open(path)
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message ?: ""
                    if (msg.contains("error=4")) {
                        _needsPassword.value = true
                        _isLoading.value = false
                        return@launch
                    }
                    return@launch
                }
                afterDocumentOpened()
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Called after document opens successfully (with or without password). */
    private fun afterDocumentOpened() {
        _pageCount.value = renderer.pageCount
        _currentPage.value = 0
        _hasPassword.value = renderer.lastPassword != null
        viewModelScope.launch {
            renderCurrentPage()
            renderAllThumbnails()
            // Check for auto-save file
            val cacheDir = getAppCacheDir()
            val autoSaveFile = File(cacheDir, "auto_save_${currentDocumentPath.hashCode()}.json")
            if (autoSaveFile.exists()) {
                autoSaveFilePath = autoSaveFile.absolutePath
                _autoSaveRestoreAvailable.value = true
            }
        }
    }

    /**
     * Restore annotations from the auto-save file.
     */
    fun restoreFromAutoSave() {
        if (autoSaveFilePath.isEmpty()) return
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                loadAnnotationsFromFile(autoSaveFilePath)
            }
            if (restored != null) {
                annotationsByPage.clear()
                annotationsByPage.putAll(restored)
                // Recalculate max annotation ID
                var maxId = 0L
                for ((_, list) in annotationsByPage) {
                    for (ann in list) {
                        if (ann.id > maxId) maxId = ann.id
                    }
                }
                nextAnnotationId = maxId + 1
                refreshAnnotations()
                _hasUnsavedChanges.value = false
                startAutoSave()
                deleteAutoSaveFile()
            }
            _autoSaveRestoreAvailable.value = false
        }
    }

    /**
     * Dismiss the auto-save restore prompt and delete the temp file.
     */
    fun dismissAutoSaveRestore() {
        _autoSaveRestoreAvailable.value = false
        deleteAutoSaveFile()
    }

    // ── Page navigation ──

    fun goToPage(page: Int) {
        if (page < 0 || page >= _pageCount.value) return
        preloadGeneration += 1
        _currentPage.value = page
        viewModelScope.launch {
            _isLoading.value = true
            renderCurrentPage()
            _isLoading.value = false
            
            // Predictive Pre-Rendering: render next and previous page into memory
            preloadNeighboringPages(page, preloadGeneration)
        }
        refreshAnnotations()
    }

    private fun preloadNeighboringPages(centerPage: Int, generation: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            // The editor renders at full page resolution (no zoom state), so the
            // look-ahead scale matches renderCurrentPage exactly (spec 003 R4).
            val zoom = 1f
            val neighbors = listOf(centerPage - 2, centerPage - 1, centerPage + 1, centerPage + 2)
            for (p in neighbors) {
                // Abandon stale preparation from a previous navigation (FR-003).
                if (generation != preloadGeneration) return@launch
                if (p in 0 until renderer.pageCount && !pageBitmapCache.contains(p)) {
                    val size = renderer.getPageSize(p)
                    if (size.first > 0) {
                        val w = (size.first * zoom).toInt().coerceAtLeast(1)
                        val h = (size.second * zoom).toInt().coerceAtLeast(1)
                        val bmp = renderer.renderPage(p, w, h)
                        if (bmp != null) {
                            pageBitmapCache.put(p, bmp)
                        }
                    }
                }
            }
        }
    }

    fun nextPage() = goToPage(_currentPage.value + 1)
    fun previousPage() = goToPage(_currentPage.value - 1)

    // ── Tool mode ──

    fun setToolMode(mode: AnnotationOverlay.ToolMode) {
        _toolMode.value = mode
    }

    fun setStrokeColor(color: Int) {
        _strokeColor.value = color
    }

    fun setStrokeWidth(width: Float) {
        _strokeWidth.value = width
    }

    fun addUnderline(pageIndex: Int, rect: RectF) {
        val annotation = PDFAnnotation.Underline(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            rect = rect,
            color = _strokeColor.value,
            strokeWidthPx = _strokeWidth.value
        )
        addAnnotation(annotation)
    }

    fun addStrikethrough(pageIndex: Int, rect: RectF) {
        val annotation = PDFAnnotation.Strikethrough(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            rect = rect,
            color = _strokeColor.value,
            strokeWidthPx = _strokeWidth.value
        )
        addAnnotation(annotation)
    }

    fun addWatermark(pageIndex: Int, text: String) {
        val annotation = PDFAnnotation.Watermark(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            text = text,
            color = _strokeColor.value,
            fontSizePx = 48f
        )
        addAnnotation(annotation)
    }

    /** Add watermark at a user-specified position (from PlacementOverlay drag-to-place). */
    fun addWatermarkAtPosition(pageIndex: Int, text: String, rect: RectF) {
        val annotation = PDFAnnotation.Watermark(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            text = text,
            color = _strokeColor.value,
            fontSizePx = 48f,
            centerX = (rect.left + rect.right) / 2f,
            centerY = (rect.top + rect.bottom) / 2f
        )
        addAnnotation(annotation)
    }

    // ── Annotation actions ──

    fun addPathStroke(pageIndex: Int, points: List<Pair<Float, Float>>) {
        val annotation = PDFAnnotation.PathStroke(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            color = _strokeColor.value,
            strokeWidthPx = _strokeWidth.value,
            points = points
        )
        addAnnotation(annotation)
    }

    fun addHighlight(pageIndex: Int, rect: RectF) {
        val annotation = PDFAnnotation.Highlight(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            rect = rect
        )
        addAnnotation(annotation)
    }

    fun addTextBox(pageIndex: Int, x: Float, y: Float, text: String) {
        val annotation = PDFAnnotation.TextBox(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            x = x,
            y = y,
            text = text
        )
        addAnnotation(annotation)
    }

    fun addImage(pageIndex: Int, bitmap: Bitmap, rect: RectF, alpha: Float = 1f) {
        val annotation = PDFAnnotation.Image(
            id = nextAnnotationId++,
            pageIndex = pageIndex,
            bitmap = bitmap,
            rect = rect,
            alpha = alpha.coerceIn(0f, 1f)
        )
        addAnnotation(annotation)
    }

    /**
     * Removes the top-most image on [pageIndex] that contains the point (PDF coordinates)
     * and returns it, so the editor can let the user move / resize / re-tint it again.
     */
    fun pickUpImageAt(pageIndex: Int, x: Float, y: Float): PDFAnnotation.Image? {
        val list = annotationsByPage[pageIndex] ?: return null
        val idx = list.indexOfLast { it is PDFAnnotation.Image && it.rect.contains(x, y) }
        if (idx < 0) return null
        val image = list.removeAt(idx) as PDFAnnotation.Image
        if (pageIndex == _currentPage.value) refreshAnnotations()
        return image
    }

    fun undo() {
        val page = _currentPage.value
        val pageAnnotations = annotationsByPage[page] ?: return
        if (pageAnnotations.isNotEmpty()) {
            pageAnnotations.removeAt(pageAnnotations.lastIndex)
            refreshAnnotations()
            _hasUnsavedChanges.value = annotationsByPage.values.any { it.isNotEmpty() }
        }
    }

    fun clearPage() {
        annotationsByPage.remove(_currentPage.value)
        refreshAnnotations()
        _hasUnsavedChanges.value = annotationsByPage.values.any { it.isNotEmpty() }
    }

    // ── Save pipeline ──

    /**
     * Flatten all annotations into the current PDF document.
     * Must be called from [Dispatchers.IO].
     * @return true if all annotations were applied successfully.
     */
    private suspend fun saveAnnotationsToDoc(docHandle: Long): Boolean = withContext(Dispatchers.IO) {
        var success = true
        for ((pageIndex, annotations) in annotationsByPage) {
            val pdfSize = renderer.getPageSize(pageIndex)
            val pdfH = pdfSize.second.toFloat()
            if (pdfH <= 0) {
                android.util.Log.w("PDFEditorVM", "Skipping page $pageIndex due to invalid height")
                continue
            }

            for (annotation in annotations) {
                val ok = when (annotation) {
                    is PDFAnnotation.PathStroke -> {
                        // Flip each point's Y
                        val flippedPoints = FloatArray(annotation.points.size * 2)
                        annotation.points.forEachIndexed { i, (x, y) ->
                            flippedPoints[i * 2] = x
                            flippedPoints[i * 2 + 1] = pdfH - y
                        }
                        NativePdfBridge.nativeInsertPathStroke(
                            docHandle, pageIndex, flippedPoints,
                            annotation.color, annotation.strokeWidthPx
                        )
                    }
                    is PDFAnnotation.Highlight -> {
                        NativePdfBridge.nativeInsertHighlight(
                            docHandle, pageIndex,
                            annotation.rect.left, pdfH - annotation.rect.top,
                            annotation.rect.right, pdfH - annotation.rect.bottom,
                            annotation.color
                        )
                    }
                    is PDFAnnotation.TextBox -> {
                        NativePdfBridge.nativeInsertText(
                            docHandle, pageIndex,
                            annotation.text, annotation.x, pdfH - annotation.y,
                            annotation.fontSizePx, annotation.color
                        )
                    }
                    is PDFAnnotation.Underline -> {
                        NativePdfBridge.nativeInsertUnderline(
                            docHandle, pageIndex,
                            annotation.rect.left, pdfH - annotation.rect.top,
                            annotation.rect.right, pdfH - annotation.rect.bottom,
                            annotation.color, annotation.strokeWidthPx
                        )
                    }
                    is PDFAnnotation.Strikethrough -> {
                        NativePdfBridge.nativeInsertStrikethrough(
                            docHandle, pageIndex,
                            annotation.rect.left, pdfH - annotation.rect.top,
                            annotation.rect.right, pdfH - annotation.rect.bottom,
                            annotation.color, annotation.strokeWidthPx
                        )
                    }
                    is PDFAnnotation.Watermark -> {
                        NativePdfBridge.nativeInsertWatermark(
                            docHandle, pageIndex,
                            annotation.text, annotation.color,
                            annotation.fontSizePx
                        )
                    }
                    is PDFAnnotation.Image -> {
                        val w = annotation.bitmap.width
                        val h = annotation.bitmap.height
                        // PDFium expects straight (non-premultiplied) BGRA bytes. Build them
                        // explicitly and apply the user's opacity to the alpha channel so the
                        // saved PDF matches what was shown on screen.
                        val argb = IntArray(w * h)
                        val src = if (annotation.bitmap.config == Bitmap.Config.ARGB_8888) annotation.bitmap
                            else annotation.bitmap.copy(Bitmap.Config.ARGB_8888, false)
                        src.getPixels(argb, 0, w, 0, 0, w, h)
                        val opacity = annotation.alpha.coerceIn(0f, 1f)
                        val pixels = ByteArray(w * h * 4)
                        for (i in argb.indices) {
                            val c = argb[i]
                            val o = i * 4
                            pixels[o] = (c and 0xFF).toByte()                 // B
                            pixels[o + 1] = ((c shr 8) and 0xFF).toByte()     // G
                            pixels[o + 2] = ((c shr 16) and 0xFF).toByte()    // R
                            pixels[o + 3] = ((((c ushr 24) and 0xFF) * opacity).toInt()).toByte() // A
                        }

                        NativePdfBridge.nativeInsertImage(
                            docHandle, pageIndex, pixels, w, h,
                            annotation.rect.left, pdfH - annotation.rect.bottom,
                            annotation.rect.width(), annotation.rect.height()
                        )
                    }
                }
                if (!ok) {
                    android.util.Log.w("PDFEditorVM", "Failed to insert annotation $annotation")
                    success = false
                }
            }
        }
        success
    }

    // ── Annotation Export / Import ──

    /**
     * Export all annotations to a JSON file at [outputPath].
     * Uses the same serialization format as auto-save.
     * @return true on success.
     */
    fun exportAnnotations(outputPath: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val json = serializeAnnotations(annotationsByPage)
                    // Add source document info for cross-referencing
                    val root = JSONObject(json)
                    root.put("documentPath", currentDocumentPath)
                    root.put("exportedAt", System.currentTimeMillis())
                    root.put("formatVersion", 1)
                    val finalJson = root.toString(2)
                    File(outputPath).writeText(finalJson)
                    android.util.Log.i("PDFEditorVM", "Exported ${annotationsByPage.values.sumOf { it.size }} annotations")
                    true
                } catch (e: Exception) {
                    android.util.Log.w("PDFEditorVM", "Export failed: ${e.message}")
                    false
                }
            }
            if (result) InAppReviewManager.maybeLaunchReview()
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    /**
     * Import annotations from a JSON file at [inputPath].
     * Merges with existing annotations (does NOT replace them).
     * @return The number of annotations imported, or -1 on failure.
     */
    fun importAnnotations(inputPath: String, onResult: (Int) -> Unit) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                try {
                    val imported = loadAnnotationsFromFile(inputPath) ?: return@withContext -1
                    var totalImported = 0
                    for ((pageIndex, annotations) in imported) {
                        val targetList = annotationsByPage.getOrPut(pageIndex) { mutableListOf() }
                        for (ann in annotations) {
                            // Assign new IDs to avoid conflicts
                            val newAnn = when (ann) {
                                is PDFAnnotation.PathStroke -> ann.copy(id = nextAnnotationId++)
                                is PDFAnnotation.Highlight -> ann.copy(id = nextAnnotationId++)
                                is PDFAnnotation.TextBox -> ann.copy(id = nextAnnotationId++)
                                is PDFAnnotation.Underline -> ann.copy(id = nextAnnotationId++)
                                is PDFAnnotation.Strikethrough -> ann.copy(id = nextAnnotationId++)
                                is PDFAnnotation.Watermark -> ann.copy(id = nextAnnotationId++)
                                is PDFAnnotation.Image -> ann.copy(id = nextAnnotationId++)
                            }
                            targetList.add(newAnn)
                            totalImported++
                        }
                    }
                    _hasUnsavedChanges.value = true
                    startAutoSave()
                    refreshAnnotations()
                    android.util.Log.i("PDFEditorVM", "Imported $totalImported annotations")
                    totalImported
                } catch (e: Exception) {
                    android.util.Log.w("PDFEditorVM", "Import failed: ${e.message}")
                    -1
                }
            }
            withContext(Dispatchers.Main) { onResult(count) }
        }
    }

    /**
     * Flatten all annotations into the PDF and save a copy to [outputPath].
     *
     * 1. For each page with annotations, load the page and insert path/highlight objects
     * 2. Regenerate page content
     * 3. Save the modified document to a new file
     *
     * All JNI calls happen on [Dispatchers.IO].
     */
    fun save(outputPath: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val docHandle = renderer.documentHandle
            if (docHandle == 0L) {
                withContext(Dispatchers.Main) { onResult(false) }
                return@launch
            }

            val result = withContext(Dispatchers.IO) {
                val applied = saveAnnotationsToDoc(docHandle)
                applied && NativePdfBridge.nativeSaveCopy(docHandle, outputPath)
            }
            if (result) {
                _hasUnsavedChanges.value = false
                cancelAutoSave()
                deleteAutoSaveFile()
            }
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        pageBitmapCache.clear()
        // Recycle thumbnail bitmaps — safe here because no Compose frame is
        // drawing once the ViewModel (and its screen) is destroyed.
        thumbnailCache.values.forEach { it.recycle() }
        thumbnailCache.clear()
        autoSaveJob?.cancel()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { renderer.close() }
    }

    // ── Internals ──

    private suspend fun renderCurrentPage() {
        val page = _currentPage.value
        if (renderer.documentHandle == 0L) return

        val cached = pageBitmapCache.get(page)
        if (cached != null) {
            _pageBitmap.value = cached
            pageBitmapCache.markDisplayed(cached)
            _currentPageSize.value = renderer.getPageSize(page)
            return
        }

        val size = renderer.getPageSize(page)
        _currentPageSize.value = size
        if (size.first <= 0 || size.second <= 0) return
        val bitmap = renderer.renderPage(page, size.first, size.second)
        if (bitmap != null) {
            // Mark displayed atomically with the put so a stale preloader
            // can never recycle the frame about to be published.
            pageBitmapCache.put(page, bitmap, display = true)
        }
        _pageBitmap.value = bitmap
    }

    private fun addAnnotation(annotation: PDFAnnotation) {
        annotationsByPage.getOrPut(annotation.pageIndex) { mutableListOf() }
            .add(annotation)
        _hasUnsavedChanges.value = true
        startAutoSave()
        if (annotation.pageIndex == _currentPage.value) {
            refreshAnnotations()
        }
    }

    private fun refreshAnnotations() {
        _currentPageAnnotations.value =
            annotationsByPage[_currentPage.value]?.toList() ?: emptyList()
    }

    // ── Auto-save helpers ──

    private fun startAutoSave() {
        if (autoSaveJob?.isActive == true) return
        autoSaveJob = viewModelScope.launch {
            while (isActive) {
                delay(60.seconds)  // 60 seconds
                if (_hasUnsavedChanges.value && currentDocumentPath.isNotBlank()) {
                    persistAutoSave()
                }
            }
        }
    }

    private fun cancelAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = null
    }

    private suspend fun persistAutoSave() {
        withContext(Dispatchers.IO) {
            try {
                val cacheDir = getAppCacheDir()
                val file = File(cacheDir, "auto_save_${currentDocumentPath.hashCode()}.json")
                val json = serializeAnnotations(annotationsByPage)
                file.writeText(json)
                android.util.Log.i("PDFEditorVM", "Auto-saved ${annotationsByPage.size} pages")
            } catch (e: Exception) {
                android.util.Log.w("PDFEditorVM", "Auto-save failed: ${e.message}")
            }
        }
    }

    /** Delete the auto-save temp file off the main thread. */
    private fun deleteAutoSaveFile() {
        if (autoSaveFilePath.isEmpty()) return
        val path = autoSaveFilePath
        autoSaveFilePath = ""
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(path).delete() }
        }
    }

    private fun getAppCacheDir(): File {
        return com.pdfallrounder.app.PDFAllRounderApp.instance.cacheDir
    }

    // ── Annotation serialization (JSON) ──

    private fun serializeAnnotations(map: Map<Int, List<PDFAnnotation>>): String {
        val root = JSONObject()
        val nextId = nextAnnotationId
        root.put("nextAnnotationId", nextId)
        val pagesArray = JSONArray()
        for ((pageIndex, annotations) in map) {
            val pageObj = JSONObject()
            pageObj.put("pageIndex", pageIndex)
            val annArray = JSONArray()
            for (ann in annotations) {
                annArray.put(serializeAnnotation(ann))
            }
            pageObj.put("annotations", annArray)
            pagesArray.put(pageObj)
        }
        root.put("pages", pagesArray)
        return root.toString()
    }

    private fun serializeAnnotation(ann: PDFAnnotation): JSONObject {
        return when (ann) {
            is PDFAnnotation.PathStroke -> {
                JSONObject().apply {
                    put("type", "path_stroke")
                    put("id", ann.id)
                    put("pageIndex", ann.pageIndex)
                    put("color", ann.color)
                    put("strokeWidthPx", ann.strokeWidthPx.toDouble())
                    val pts = JSONArray()
                    for ((x, y) in ann.points) {
                        val pt = JSONArray()
                        pt.put(x.toDouble())
                        pt.put(y.toDouble())
                        pts.put(pt)
                    }
                    put("points", pts)
                }
            }
            is PDFAnnotation.Highlight -> {
                JSONObject().apply {
                    put("type", "highlight")
                    put("id", ann.id)
                    put("pageIndex", ann.pageIndex)
                    put("color", ann.color)
                    put("borderColor", ann.borderColor)
                    put("left", ann.rect.left.toDouble())
                    put("top", ann.rect.top.toDouble())
                    put("right", ann.rect.right.toDouble())
                    put("bottom", ann.rect.bottom.toDouble())
                }
            }
            is PDFAnnotation.TextBox -> {
                JSONObject().apply {
                    put("type", "text_box")
                    put("id", ann.id)
                    put("pageIndex", ann.pageIndex)
                    put("x", ann.x.toDouble())
                    put("y", ann.y.toDouble())
                    put("text", ann.text)
                    put("color", ann.color)
                    put("fontSizePx", ann.fontSizePx.toDouble())
                }
            }
            is PDFAnnotation.Underline -> {
                JSONObject().apply {
                    put("type", "underline")
                    put("id", ann.id)
                    put("pageIndex", ann.pageIndex)
                    put("color", ann.color)
                    put("strokeWidthPx", ann.strokeWidthPx.toDouble())
                    put("left", ann.rect.left.toDouble())
                    put("top", ann.rect.top.toDouble())
                    put("right", ann.rect.right.toDouble())
                    put("bottom", ann.rect.bottom.toDouble())
                }
            }
            is PDFAnnotation.Strikethrough -> {
                JSONObject().apply {
                    put("type", "strikethrough")
                    put("id", ann.id)
                    put("pageIndex", ann.pageIndex)
                    put("color", ann.color)
                    put("strokeWidthPx", ann.strokeWidthPx.toDouble())
                    put("left", ann.rect.left.toDouble())
                    put("top", ann.rect.top.toDouble())
                    put("right", ann.rect.right.toDouble())
                    put("bottom", ann.rect.bottom.toDouble())
                }
            }
            is PDFAnnotation.Watermark -> {
                JSONObject().apply {
                    put("type", "watermark")
                    put("id", ann.id)
                    put("pageIndex", ann.pageIndex)
                    put("text", ann.text)
                    put("color", ann.color)
                    put("fontSizePx", ann.fontSizePx.toDouble())
                }
            }
            is PDFAnnotation.Image -> {
                JSONObject().apply {
                    put("type", "image")
                    put("id", ann.id)
                    put("pageIndex", ann.pageIndex)
                    put("left", ann.rect.left.toDouble())
                    put("top", ann.rect.top.toDouble())
                    put("right", ann.rect.right.toDouble())
                    put("bottom", ann.rect.bottom.toDouble())
                    put("alpha", ann.alpha.toDouble())

                    val stream = java.io.ByteArrayOutputStream()
                    ann.bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    val base64 = Base64.encodeToString(stream.toByteArray(), Base64.DEFAULT)
                    put("bitmapBase64", base64)
                }
            }
        }
    }

    private fun loadAnnotationsFromFile(path: String): Map<Int, MutableList<PDFAnnotation>>? {
        return try {
            val content = File(path).readText()
            val root = JSONObject(content)
            nextAnnotationId = root.optLong("nextAnnotationId", 1L)
            val result = mutableMapOf<Int, MutableList<PDFAnnotation>>()
            val pagesArray = root.getJSONArray("pages")
            for (i in 0 until pagesArray.length()) {
                val pageObj = pagesArray.getJSONObject(i)
                val pageIndex = pageObj.getInt("pageIndex")
                val annArray = pageObj.getJSONArray("annotations")
                val list = mutableListOf<PDFAnnotation>()
                for (j in 0 until annArray.length()) {
                    val annObj = annArray.getJSONObject(j)
                    val type = annObj.getString("type")
                    val annotation = deserializeAnnotation(annObj, type)
                    if (annotation != null) list.add(annotation)
                }
                result[pageIndex] = list
            }
            result
        } catch (e: Exception) {
            android.util.Log.w("PDFEditorVM", "Failed to load auto-save: ${e.message}")
            null
        }
    }

    private fun deserializeAnnotation(obj: JSONObject, type: String): PDFAnnotation? {
        return try {
            when (type) {
                "path_stroke" -> {
                    val ptsArray = obj.getJSONArray("points")
                    val points = mutableListOf<Pair<Float, Float>>()
                    for (i in 0 until ptsArray.length()) {
                        val pt = ptsArray.getJSONArray(i)
                        points.add(Pair(pt.getDouble(0).toFloat(), pt.getDouble(1).toFloat()))
                    }
                    PDFAnnotation.PathStroke(
                        id = obj.getLong("id"),
                        pageIndex = obj.getInt("pageIndex"),
                        color = obj.getInt("color"),
                        strokeWidthPx = obj.getDouble("strokeWidthPx").toFloat(),
                        points = points
                    )
                }
                "highlight" -> {
                    PDFAnnotation.Highlight(
                        id = obj.getLong("id"),
                        pageIndex = obj.getInt("pageIndex"),
                        rect = android.graphics.RectF(
                            obj.getDouble("left").toFloat(),
                            obj.getDouble("top").toFloat(),
                            obj.getDouble("right").toFloat(),
                            obj.getDouble("bottom").toFloat()
                        ),
                        color = obj.getInt("color"),
                        borderColor = obj.getInt("borderColor")
                    )
                }
                "text_box" -> {
                    PDFAnnotation.TextBox(
                        id = obj.getLong("id"),
                        pageIndex = obj.getInt("pageIndex"),
                        x = obj.getDouble("x").toFloat(),
                        y = obj.getDouble("y").toFloat(),
                        text = obj.getString("text"),
                        color = obj.getInt("color"),
                        fontSizePx = obj.getDouble("fontSizePx").toFloat()
                    )
                }
                "underline" -> {
                    PDFAnnotation.Underline(
                        id = obj.getLong("id"),
                        pageIndex = obj.getInt("pageIndex"),
                        rect = android.graphics.RectF(
                            obj.getDouble("left").toFloat(),
                            obj.getDouble("top").toFloat(),
                            obj.getDouble("right").toFloat(),
                            obj.getDouble("bottom").toFloat()
                        ),
                        color = obj.getInt("color"),
                        strokeWidthPx = obj.getDouble("strokeWidthPx").toFloat()
                    )
                }
                "strikethrough" -> {
                    PDFAnnotation.Strikethrough(
                        id = obj.getLong("id"),
                        pageIndex = obj.getInt("pageIndex"),
                        rect = android.graphics.RectF(
                            obj.getDouble("left").toFloat(),
                            obj.getDouble("top").toFloat(),
                            obj.getDouble("right").toFloat(),
                            obj.getDouble("bottom").toFloat()
                        ),
                        color = obj.getInt("color"),
                        strokeWidthPx = obj.getDouble("strokeWidthPx").toFloat()
                    )
                }
                "watermark" -> {
                    PDFAnnotation.Watermark(
                        id = obj.getLong("id"),
                        pageIndex = obj.getInt("pageIndex"),
                        text = obj.getString("text"),
                        color = obj.getInt("color"),
                        fontSizePx = obj.getDouble("fontSizePx").toFloat()
                    )
                }
                "image" -> {
                    val base64 = obj.getString("bitmapBase64")
                    val bytes = Base64.decode(base64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    PDFAnnotation.Image(
                        id = obj.getLong("id"),
                        pageIndex = obj.getInt("pageIndex"),
                        bitmap = bitmap,
                        rect = android.graphics.RectF(
                            obj.getDouble("left").toFloat(),
                            obj.getDouble("top").toFloat(),
                            obj.getDouble("right").toFloat(),
                            obj.getDouble("bottom").toFloat()
                        ),
                        alpha = obj.optDouble("alpha", 1.0).toFloat()
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            android.util.Log.w("PDFEditorVM", "Failed to deserialize annotation: ${e.message}")
            null
        }
    }
}
