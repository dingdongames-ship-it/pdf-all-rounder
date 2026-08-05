package com.pdfallrounder.app.presentation.viewmodel

import com.google.ai.client.generativeai.GenerativeModel
import com.pdfallrounder.app.BuildConfig
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.repository.PDFRepository
import com.pdfallrounder.app.native.PDFBridge
import com.pdfallrounder.app.presentation.TTSEngine
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** A single text line in reflow mode with its font size. */
data class ReflowLine(
    val text: String,
    val fontSize: Float,
    val isParagraphBreak: Boolean = false
)

/** A single entry in the PDF outline (bookmark tree). */
data class OutlineItem(
    val title: String,
    val pageIndex: Int,
    val depth: Int
)

/** Document metadata extracted from the PDF. */
data class Metadata(
    val title: String?,
    val author: String?,
    val subject: String?,
    val keywords: String?
)

/**
 * State for a single PDF reading session.
 * Created when the user opens a document and cleared when they return to the file list.
 */
class PDFReaderViewModel : ViewModel() {

    private val renderer = PDFRenderer()
    private val repository: PDFRepository by lazy {
        PDFRepository(
            PDFAllRounderApp.instance.database.pdfDao(),
            PDFAllRounderApp.instance.database.bookmarkDao(),
            PDFAllRounderApp.instance.database.trashDao()
        )
    }

    private var currentDocumentPath: String = ""
    private var currentDocumentId: Long = 0L
    private var bookmarkJob: Job? = null

    /** Persist the current page to the database (reading progress). */
    private fun persistCurrentPage() {
        val id = currentDocumentId
        val page = _currentPage.value
        if (id > 0L) {
            viewModelScope.launch {
                repository.updateLastPage(id, page)
            }
        }
    }

    // ── Password state ──

    private val _needsPassword = MutableStateFlow(false)
    val needsPassword: StateFlow<Boolean> = _needsPassword.asStateFlow()

    private val _passwordError = MutableStateFlow<String?>(null)
    val passwordError: StateFlow<String?> = _passwordError.asStateFlow()

    /** Retry opening the document with a password. */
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
                    _error.value = msg
                    return@launch
                }
                _needsPassword.value = false
                _passwordError.value = null
                _pageCount.value = renderer.pageCount
                val resumePage = 0
                _currentPage.value = resumePage
                renderCurrentPage()
                renderAllThumbnails()
                loadOutline()
                loadMetadata()
                loadFormFields()
            } catch (e: Exception) {
                _error.value = e.message ?: "Failed to open document"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Cancel opening — go back. */
    fun cancelPassword() {
        _needsPassword.value = false
        _passwordError.value = null
        _error.value = "Password required — document not opened"
    }

    // ── Document state ──

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _pageCount = MutableStateFlow(0)
    val pageCount: StateFlow<Int> = _pageCount.asStateFlow()

    private val _pageBitmap = MutableStateFlow<Bitmap?>(null)
    val pageBitmap: StateFlow<Bitmap?> = _pageBitmap.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Current zoom scale (1.0 = fit-width). */
    private val _zoom = MutableStateFlow(1.0f)
    val zoom: StateFlow<Float> = _zoom.asStateFlow()

    // ── Thumbnails ──

    private val _thumbnails = MutableStateFlow<List<Bitmap?>>(emptyList())
    val thumbnails: StateFlow<List<Bitmap?>> = _thumbnails.asStateFlow()

    /**
     * LRU thumbnail cache — keeps at most 20 rendered thumbnails.
     * Thumbnails are also referenced by the [_thumbnails] state list, so they
     * are recycled only at teardown (see [onCleared]) — never on eviction,
     * to avoid recycling a bitmap that Compose is still drawing.
     */
    private val thumbnailCache = object : LinkedHashMap<Int, Bitmap>(20, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>): Boolean = size > 20
    }

    /**
     * LRU Page Cache — keeps at most 5 full-res page bitmaps for instant flipping.
     * The currently displayed page is always the most-recently-used entry, so the
     * evicted (eldest) page is never the one on screen — safe to recycle here.
     */
    private val pageBitmapCache = object : LinkedHashMap<Int, Bitmap>(5, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>): Boolean {
            if (size > 5) {
                eldest.value.recycle()
                return true
            }
            return false
        }
    }

    // The cache is shared by the current-page render, the ±1 adjacent preloader
    // and the ±2 look-ahead preloader (each on its own coroutine), so every
    // access is serialized on the map instance to avoid LinkedHashMap corruption.
    private fun cachedPageBitmap(page: Int): Bitmap? =
        synchronized(pageBitmapCache) { pageBitmapCache[page] }

    private fun isPageCached(page: Int): Boolean =
        synchronized(pageBitmapCache) { pageBitmapCache.containsKey(page) }

    private fun cachePageBitmap(page: Int, bmp: Bitmap) {
        synchronized(pageBitmapCache) {
            val replaced = pageBitmapCache.put(page, bmp)
            // A concurrent preloader may have rendered the same page first —
            // recycle the loser instead of leaking its pixel buffer. Never
            // recycle the bitmap currently published to _pageBitmap: a slow
            // preloader finishing after renderCurrentPage must not recycle the
            // very frame Compose is drawing (MutableStateFlow.value is safe to
            // read here).
            if (replaced != null && replaced !== bmp && !replaced.isRecycled &&
                replaced !== _pageBitmap.value
            ) {
                replaced.recycle()
            }
        }
    }

    /** Render thumbnails for all pages at ~100px wide. Call after document opens. */
    fun renderAllThumbnails() {
        viewModelScope.launch {
            val count = _pageCount.value
            if (count == 0) return@launch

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

                val thumbW = 100
                val thumbH = (size.second.toFloat() / size.first * thumbW).toInt().coerceAtLeast(50)

                val bmp = withContext(Dispatchers.IO) {
                    renderer.renderPage(page, thumbW, thumbH)
                }
                if (bmp != null) {
                    thumbnailCache[page] = bmp
                    list[page] = bmp
                }
            }
            _thumbnails.value = list.toList()
        }
    }

    // ── Search state ──

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Pair<Int, Int>>>(emptyList())
    val searchResults: StateFlow<List<Pair<Int, Int>>> = _searchResults.asStateFlow()

    private val _currentSearchResult = MutableStateFlow(-1)
    val currentSearchResult: StateFlow<Int> = _currentSearchResult.asStateFlow()

    private val _pageText = MutableStateFlow("")
    val pageText: StateFlow<String> = _pageText.asStateFlow()

    /** Search highlight rects in PDF coordinates: [left, top, right, bottom] per match. */
    private val _searchHighlightRects = MutableStateFlow<List<android.graphics.RectF>>(emptyList())
    val searchHighlightRects: StateFlow<List<android.graphics.RectF>> = _searchHighlightRects.asStateFlow()

    // Cache text page handles per page index
    private val textPageHandles = mutableMapOf<Int, Long>()

    // ── Bookmark state ──

    /** Reactive list of bookmarks for the current document. */
    private val _bookmarks = MutableStateFlow<List<com.pdfallrounder.app.data.local.db.BookmarkEntity>>(emptyList())
    val bookmarks: StateFlow<List<com.pdfallrounder.app.data.local.db.BookmarkEntity>> = _bookmarks.asStateFlow()

    /** Whether the current page is bookmarked. */
    private val _isBookmarked = MutableStateFlow(false)
    val isBookmarked: StateFlow<Boolean> = _isBookmarked.asStateFlow()

    /** Toggle bookmark on the current page. */
    fun toggleBookmark() {
        viewModelScope.launch {
            val path = currentDocumentPath
            val page = _currentPage.value
            if (path.isBlank()) return@launch

            if (_isBookmarked.value) {
                repository.removeBookmark(path, page)
                // _isBookmarked updated via flow collection
            } else {
                repository.addBookmark(path, page)
                // _isBookmarked updated via flow collection
            }
        }
    }

    /** Remove a specific bookmark by document path and page index. */
    fun removeBookmarkAt(docPath: String, page: Int) {
        viewModelScope.launch {
            repository.removeBookmark(docPath, page)
        }
    }

    /** Navigate to a specific bookmarked page. */
    fun goToBookmark(page: Int) = goToPage(page)

    // ── Initialization ──

    /** Open a document and render the first page (or resume from last page). */
    fun openDocument(path: String) {
        currentDocumentPath = path
        // Load document ID for progress tracking
        viewModelScope.launch {
            currentDocumentId = repository.getByPath(path)?.id ?: 0L
        }
        // Observe bookmarks for this document (cancel previous to avoid leaks)
        bookmarkJob?.cancel()
        bookmarkJob = repository.getBookmarksFlow(path)
            .onEach { list: List<com.pdfallrounder.app.data.local.db.BookmarkEntity> ->
                _bookmarks.value = list
                _isBookmarked.value = list.any { it.pageIndex == _currentPage.value }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val result = renderer.open(path)
                if (result.isFailure) {
                    val msg = result.exceptionOrNull()?.message ?: "Unknown error"
                    // Check if this is a password-protected document
                    if (msg.contains("error=4")) {
                        _needsPassword.value = true
                        _isLoading.value = false
                        return@launch
                    }
                    _error.value = msg
                    return@launch
                }
                _pageCount.value = renderer.pageCount
                // Resume from last page or start at 0
                val savedDoc = repository.getByPath(path)
                val resumePage = savedDoc?.lastPage?.coerceIn(0, renderer.pageCount - 1) ?: 0
                _currentPage.value = resumePage
                renderCurrentPage()
                renderAllThumbnails()
                loadOutline()
                loadMetadata()
                loadFormFields()
                // Restore bookmark state for the resumed page
                _isBookmarked.value = _bookmarks.value.any { it.pageIndex == resumePage }
            } catch (e: Exception) {
                _error.value = e.message ?: "Failed to open document"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Navigate to a specific page (zero-based). */
    fun goToPage(page: Int) {
        if (page < 0 || page >= renderer.pageCount) return
        _currentPage.value = page
        persistCurrentPage()
        viewModelScope.launch {
            renderCurrentPage()
            loadPageText()
            refreshReflowIfActive()
            loadFormFields()
            
            // Extra-Mile: Predictive pre-loading of adjacent pages
            preloadNeighboringPages(page)
        }
    }

    private fun preloadNeighboringPages(centerPage: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            // Predictive Pre-Rendering: render two pages ahead and behind into memory
            val neighbors = listOf(centerPage - 2, centerPage - 1, centerPage + 1, centerPage + 2)
            for (p in neighbors) {
                if (p in 0 until renderer.pageCount && !isPageCached(p)) {
                    val size = renderer.getPageSize(p)
                    if (size.first > 0) {
                        val scale = _zoom.value
                        val w = (size.first * scale).toInt().coerceAtLeast(1)
                        val h = (size.second * scale).toInt().coerceAtLeast(1)
                        
                        val bmp = renderer.renderPage(p, w, h)
                        if (bmp != null) {
                            cachePageBitmap(p, bmp)
                        }
                    }
                }
            }
        }
    }

    /** Go to the next page. */
    fun nextPage() = goToPage(_currentPage.value + 1)

    /** Go to the previous page. */
    fun previousPage() = goToPage(_currentPage.value - 1)

    /** Update the zoom level and re-render the current page at the new resolution. */
    fun setZoom(scale: Float) {
        _zoom.value = scale.coerceIn(0.25f, 5.0f)
        viewModelScope.launch { renderCurrentPage() }
    }

    // ── Search ──

    /** Toggle search mode on/off. */
    fun toggleSearch() {
        _isSearchActive.value = !_isSearchActive.value
        if (!_isSearchActive.value) {
            clearSearch()
        }
    }

    /** Perform a search across the current page. */
    fun search(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            _currentSearchResult.value = -1
            return
        }

        viewModelScope.launch {
            val (results, rects) = withContext(Dispatchers.IO) {
                val pageIdx = _currentPage.value
                val tp = getOrLoadTextPage(pageIdx)
                if (tp == 0L) return@withContext Pair(emptyList<Pair<Int, Int>>(), emptyList<android.graphics.RectF>())

                val raw = PDFBridge.nativeSearchText(tp, query)
                val pairs = raw?.let { arr ->
                    (0 until arr.size step 2).map { i ->
                        Pair(arr[i], arr[i + 1])
                    }
                } ?: emptyList()

                // Load bounding boxes for all results
                // PDFium returns PDF Point coordinates (Y-up, origin bottom-left).
                // We must scale these to the current rendered bitmap pixels and flip Y.
                val bitmap = _pageBitmap.value
                val pdfSize = renderer.getPageSize(pageIdx)
                
                val rects = if (pairs.isNotEmpty() && bitmap != null && pdfSize.first > 0) {
                    val floats = PDFBridge.nativeGetSearchRects(tp, raw)
                    val scaleX = bitmap.width.toFloat() / pdfSize.first
                    val scaleY = bitmap.height.toFloat() / pdfSize.second
                    val pdfH = pdfSize.second.toFloat()

                    (0 until floats.size step 4).map { i ->
                        val l = floats[i]; val t = floats[i + 1]
                        val r = floats[i + 2]; val b = floats[i + 3]
                        
                        // Flip Y and scale to bitmap pixels
                        // PDF t (top) is higher than b (bottom), so (pdfH - t) is smaller than (pdfH - b)
                        android.graphics.RectF(
                            l * scaleX,
                            (pdfH - t) * scaleY,
                            r * scaleX,
                            (pdfH - b) * scaleY
                        )
                    }
                } else emptyList()

                Pair(pairs, rects)
            }
            _searchResults.value = results
            _searchHighlightRects.value = rects
            _currentSearchResult.value = if (results.isNotEmpty()) 0 else -1
        }
    }

    /** Navigate to the next search result. */
    fun nextSearchResult() {
        val results = _searchResults.value
        if (results.isEmpty()) return
        _currentSearchResult.value = (_currentSearchResult.value + 1).coerceAtMost(results.size - 1)
    }

    /** Navigate to the previous search result. */
    fun previousSearchResult() {
        val results = _searchResults.value
        if (results.isEmpty()) return
        _currentSearchResult.value = (_currentSearchResult.value - 1).coerceAtLeast(0)
    }

    /** Clear search state. */
    fun clearSearch() {
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _searchHighlightRects.value = emptyList()
        _currentSearchResult.value = -1
    }

    /** Get the text of the current page (for copy or summarizer input). */
    fun getCurrentPageText(): String = _pageText.value

    // ── Find / Search across all pages ──

    /** A search match across the entire document. */
    data class GlobalSearchMatch(
        val pageIndex: Int,
        val charIndex: Int,
        val charCount: Int
    )

    private val _globalSearchQuery = MutableStateFlow("")
    val globalSearchQuery: StateFlow<String> = _globalSearchQuery.asStateFlow()

    private val _globalSearchResults = MutableStateFlow<List<GlobalSearchMatch>>(emptyList())
    val globalSearchResults: StateFlow<List<GlobalSearchMatch>> = _globalSearchResults.asStateFlow()

    private val _isGlobalSearchActive = MutableStateFlow(false)
    val isGlobalSearchActive: StateFlow<Boolean> = _isGlobalSearchActive.asStateFlow()

    private val _isGlobalSearching = MutableStateFlow(false)
    val isGlobalSearching: StateFlow<Boolean> = _isGlobalSearching.asStateFlow()

    /** Open the global search panel (activated by button press). */
    fun openGlobalSearch() {
        _isGlobalSearchActive.value = true
        _globalSearchResults.value = emptyList()
    }

    /**
     * Search across ALL pages for the given query.
     * Results are grouped and sorted by page index.
     */
    fun searchAllPages(query: String) {
        _globalSearchQuery.value = query
        if (query.isBlank()) {
            _globalSearchResults.value = emptyList()
            _isGlobalSearchActive.value = false
            return
        }

        _isGlobalSearchActive.value = true
        _isGlobalSearching.value = true

        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                val docHandle = renderer.documentHandle
                if (docHandle == 0L) return@withContext emptyList<GlobalSearchMatch>()

                val totalPages = renderer.pageCount
                val allMatches = mutableListOf<GlobalSearchMatch>()

                for (page in 0 until totalPages) {
                    val tp = PDFBridge.nativeLoadTextPage(docHandle, page)
                    if (tp == 0L) continue

                    val raw = PDFBridge.nativeSearchText(tp, query)
                    if (raw.isNotEmpty()) {
                        for (i in 0 until raw.size step 2) {
                            allMatches.add(
                                GlobalSearchMatch(
                                    pageIndex = page,
                                    charIndex = raw[i],
                                    charCount = raw[i + 1]
                                )
                            )
                        }
                    }

                    PDFBridge.nativeCloseTextPage(tp)
                }

                allMatches
            }
            _globalSearchResults.value = results
            _isGlobalSearching.value = false
        }
    }

    /** Navigate to a specific page from a global search result. */
    fun goToGlobalSearchResult(match: GlobalSearchMatch) {
        goToPage(match.pageIndex)
        // Set up the per-page search to highlight this result
        _searchQuery.value = _globalSearchQuery.value
        _isSearchActive.value = true
        viewModelScope.launch {
            val tp = getOrLoadTextPage(match.pageIndex)
            if (tp == 0L) return@launch
            val raw = PDFBridge.nativeSearchText(tp, _globalSearchQuery.value)
            val pairs = (0 until raw.size step 2).map { i ->
                Pair(raw[i], raw[i + 1])
            }
            _searchResults.value = pairs
            // Find which result index matches our target
            val idx = pairs.indexOfFirst { it.first == match.charIndex && it.second == match.charCount }
            _currentSearchResult.value = if (idx >= 0) idx else 0
        }
    }

    // ── Form Filling ──

    private val _formFields = MutableStateFlow<List<com.pdfallrounder.app.domain.model.FormField>>(emptyList())
    val formFields: StateFlow<List<com.pdfallrounder.app.domain.model.FormField>> = _formFields.asStateFlow()

    private val _selectedFormField = MutableStateFlow<com.pdfallrounder.app.domain.model.FormField?>(null)
    val selectedFormField: StateFlow<com.pdfallrounder.app.domain.model.FormField?> = _selectedFormField.asStateFlow()

    private val _hasFormFields = MutableStateFlow(false)
    val hasFormFields: StateFlow<Boolean> = _hasFormFields.asStateFlow()

    private val _isAiFillingForm = MutableStateFlow(false)
    val isAiFillingForm: StateFlow<Boolean> = _isAiFillingForm.asStateFlow()

    private val generativeModel by lazy {
        if (BuildConfig.GEMINI_API_KEY.isNotBlank()) {
            GenerativeModel(modelName = "gemini-1.5-flash", apiKey = BuildConfig.GEMINI_API_KEY)
        } else null
    }

    /** Use Gemini to suggest values for form fields on the current page. */
    fun autoFillForm() {
        val fields = _formFields.value
        if (fields.isEmpty() || generativeModel == null) return

        viewModelScope.launch {
            _isAiFillingForm.value = true
            try {
                val fieldInfo = fields.joinToString("\n") { "${it.name} (${it.type})" }
                val prompt = "Based on common document patterns, suggest values for these PDF form fields. " +
                        "Return a JSON object where keys are field names and values are the suggested text. " +
                        "Fields:\n$fieldInfo"

                val response = generativeModel?.generateContent(prompt)
                val jsonStr = response?.text?.substringAfter("```json")?.substringBefore("```")?.trim()
                
                if (jsonStr != null) {
                    val json = org.json.JSONObject(jsonStr)
                    fields.forEach { field ->
                        if (json.has(field.name)) {
                            setFormFieldValue(field, json.getString(field.name))
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("PDFReaderVM", "AI Auto-fill failed: ${e.message}")
            } finally {
                _isAiFillingForm.value = false
            }
        }
    }

    /** Load form fields for the current page. Call after document opens and on page change. */
    private fun loadFormFields() {
        viewModelScope.launch {
            val fields = withContext(Dispatchers.IO) {
                val handle = renderer.documentHandle
                if (handle == 0L) return@withContext emptyList<com.pdfallrounder.app.domain.model.FormField>()

                val raw = PDFBridge.nativeGetFormFields(handle, _currentPage.value)
                if (raw.isEmpty()) return@withContext emptyList()

                // Raw is [name, type, value, left, top, right, bottom, ...]
                val pageH = _pageBitmap.value?.height ?: 0

                raw.toList().chunked(7).mapNotNull { chunk: List<String> ->
                    if (chunk.size < 7) return@mapNotNull null
                    val name = chunk[0]
                    val type = com.pdfallrounder.app.domain.model.FormFieldType.fromPdfium(chunk[1])
                    val value = chunk[2]
                    val left = chunk[3].toFloatOrNull() ?: 0f
                    val top = chunk[4].toFloatOrNull() ?: 0f
                    val right = chunk[5].toFloatOrNull() ?: 0f
                    val bottom = chunk[6].toFloatOrNull() ?: 0f

                    com.pdfallrounder.app.domain.model.FormField(
                        name = name,
                        type = type,
                        value = value,
                        rect = android.graphics.RectF(left, pageH - top, right, pageH - bottom)
                    )
                }
            }
            _formFields.value = fields
            _hasFormFields.value = fields.isNotEmpty()
        }
    }

    /** Select a form field to edit (shows dialog for text fields). */
    fun selectFormField(field: com.pdfallrounder.app.domain.model.FormField) {
        _selectedFormField.value = field
    }

    /** Clear the selected form field. */
    fun clearSelectedFormField() {
        _selectedFormField.value = null
    }

    /** Set the value of a form field and persist it to the PDF. */
    fun setFormFieldValue(field: com.pdfallrounder.app.domain.model.FormField, newValue: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                PDFBridge.nativeSetFormFieldValue(
                    renderer.documentHandle,
                    _currentPage.value,
                    field.name,
                    newValue
                )
            }
            if (ok) {
                // Update local state
                field.value = newValue
                _formFields.value = _formFields.value.toList()  // trigger recomposition
                // Re-render to show updated field visually
                renderCurrentPage()
            }
            _selectedFormField.value = null
        }
    }

    // ── Image Extraction ──

    /** An extracted image from the PDF. */
    data class ExtractedImage(
        val bitmap: android.graphics.Bitmap,
        val width: Int,
        val height: Int,
        val positionLeft: Float,
        val positionTop: Float,
        val positionRight: Float,
        val positionBottom: Float,
        val pageIndex: Int
    )

    private val _extractedImages = MutableStateFlow<List<ExtractedImage>>(emptyList())
    val extractedImages: StateFlow<List<ExtractedImage>> = _extractedImages.asStateFlow()

    private val _isExtracting = MutableStateFlow(false)
    val isExtracting: StateFlow<Boolean> = _isExtracting.asStateFlow()

    /** Extract embedded images from the current page. */
    fun extractImagesFromCurrentPage() {
        viewModelScope.launch {
            _isExtracting.value = true
            val page = _currentPage.value
            val images = withContext(Dispatchers.IO) {
                val handle = renderer.documentHandle
                if (handle == 0L) return@withContext emptyList<ExtractedImage>()

                val raw = PDFBridge.nativeExtractPageImages(handle, page)
                if (raw.isEmpty()) return@withContext emptyList()

                raw.mapNotNull { pair ->
                    if (pair.size < 2) return@mapNotNull null
                    val pixels = pair[0] as? ByteArray ?: return@mapNotNull null
                    val meta = (pair[1] as? String) ?: return@mapNotNull null
                    val parts = meta.split(",")
                    if (parts.size < 6) return@mapNotNull null

                    val w = parts[0].toIntOrNull() ?: return@mapNotNull null
                    val h = parts[1].toIntOrNull() ?: return@mapNotNull null
                    val l = parts[2].toFloatOrNull() ?: 0f
                    val b = parts[3].toFloatOrNull() ?: 0f
                    val r = parts[4].toFloatOrNull() ?: 0f
                    val t = parts[5].toFloatOrNull() ?: 0f

                    if (w <= 0 || h <= 0) return@mapNotNull null

                    // PDFium returns BGRA (Blue, Green, Red, Alpha) pixels.
                    // Android Bitmap.Config.ARGB_8888 expects RGBA (Red, Green, Blue, Alpha).
                    // Swap R and B channels manually.
                    val ints = IntArray(w * h)
                    for (i in 0 until pixels.size step 4) {
                        val b = pixels[i].toInt() and 0xFF
                        val g = pixels[i + 1].toInt() and 0xFF
                        val r = pixels[i + 2].toInt() and 0xFF
                        val a = if (i + 3 < pixels.size) pixels[i + 3].toInt() and 0xFF else 0xFF
                        ints[i / 4] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    val bitmap = android.graphics.Bitmap.createBitmap(
                        ints, w, h, android.graphics.Bitmap.Config.ARGB_8888
                    )

                    ExtractedImage(
                        bitmap = bitmap,
                        width = w,
                        height = h,
                        positionLeft = l,
                        positionTop = t,
                        positionRight = r,
                        positionBottom = b,
                        pageIndex = page
                    )
                }
            }
            _extractedImages.value = images
            _isExtracting.value = false
        }
    }

    /** Clear extracted images. */
    fun clearExtractedImages() {
        val old = _extractedImages.value
        _extractedImages.value = emptyList()
        // Release the full-res embedded-image pixel buffers now that they are
        // no longer in state (old list is dropped synchronously on Main).
        old.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
    }

    /** Save an extracted image to the gallery or cache. Returns the saved file path. */
    suspend fun saveExtractedImage(image: ExtractedImage): String? = withContext(Dispatchers.IO) {
        try {
            val dir = java.io.File(
                com.pdfallrounder.app.PDFAllRounderApp.instance.cacheDir,
                "extracted_images"
            )
            dir.mkdirs()
            val file = java.io.File(dir, "image_page${image.pageIndex + 1}_${System.currentTimeMillis()}.png")
            val stream = java.io.ByteArrayOutputStream()
            image.bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)
            file.writeBytes(stream.toByteArray())
            file.absolutePath
        } catch (e: Exception) {
            android.util.Log.w("PDFReaderVM", "Failed to save image: ${e.message}")
            null
        }
    }

    // ── Document Statistics ──

    /** Compute per-page word and character counts. */
    data class PageStats(val charCount: Int, val wordCount: Int)

    private val _pageStats = MutableStateFlow<PageStats?>(null)
    val pageStats: StateFlow<PageStats?> = _pageStats.asStateFlow()

    private val _totalStats = MutableStateFlow<PageStats?>(null)
    val totalStats: StateFlow<PageStats?> = _totalStats.asStateFlow()

    /** Compute stats for the current page and the full document. */
    fun computeStats() {
        viewModelScope.launch {
            val text = _pageText.value
            val pageStats = PageStats(
                charCount = text.length,
                wordCount = text.split(Regex("\\s+")).count { it.isNotBlank() }
            )
            _pageStats.value = pageStats

            // Estimate total stats from the current page
            val totalPages = _pageCount.value
            if (totalPages > 0) {
                _totalStats.value = PageStats(
                    charCount = pageStats.charCount * totalPages,
                    wordCount = pageStats.wordCount * totalPages
                )
            }
        }
    }

    /** Close the global search panel. */
    fun closeGlobalSearch() {
        _isGlobalSearchActive.value = false
        _globalSearchQuery.value = ""
        _globalSearchResults.value = emptyList()
    }

    // ── Outline / Table of Contents ──

    private val _outline = MutableStateFlow<List<OutlineItem>>(emptyList())
    val outline: StateFlow<List<OutlineItem>> = _outline.asStateFlow()

    private fun loadOutline() {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                val handle = renderer.documentHandle
                if (handle == 0L) return@withContext emptyList<OutlineItem>()
                val raw = PDFBridge.nativeGetOutline(handle) ?: return@withContext emptyList()
                // Raw is [title, page, depth, title, page, depth, ...]
                (0 until raw.size step 3).map { i ->
                    OutlineItem(
                        title = raw[i],
                        pageIndex = raw[i + 1].toIntOrNull() ?: -1,
                        depth = raw[i + 2].toIntOrNull() ?: 0
                    )
                }
            }
            _outline.value = items
        }
    }

    // ── Print / Share / Export ──

    /**
     * Print the current page via [PrintManager] + [PrintedPdfDocument] with a single page.
     * Used as a simpler fallback when the document has only one page.
     */
    private fun printCurrentPage(context: android.content.Context) {
        val page = _currentPage.value
        if (renderer.documentHandle == 0L) return

        val printManager = context.getSystemService(android.content.Context.PRINT_SERVICE) as? android.print.PrintManager
        if (printManager == null) return

        printManager.print("PDF Page ${page + 1}", object : android.print.PrintDocumentAdapter() {
            private var printAttributes: android.print.PrintAttributes? = null

            override fun onLayout(
                oldAttributes: android.print.PrintAttributes?,
                newAttributes: android.print.PrintAttributes?,
                cancellationSignal: android.os.CancellationSignal?,
                callback: android.print.PrintDocumentAdapter.LayoutResultCallback?,
                metadata: android.os.Bundle?
            ) {
                printAttributes = newAttributes
                callback?.onLayoutFinished(
                    android.print.PrintDocumentInfo.Builder("PDF Page ${page + 1}")
                        .setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build(),
                    oldAttributes != newAttributes
                )
            }

            override fun onWrite(
                pageRanges: Array<out android.print.PageRange>?,
                destination: android.os.ParcelFileDescriptor?,
                cancellationSignal: android.os.CancellationSignal?,
                callback: android.print.PrintDocumentAdapter.WriteResultCallback?
            ) {
                viewModelScope.launch {
                    withContext(Dispatchers.IO) {
                        try {
                            val bitmap = renderer.renderPage(page, 2550, 3300) ?: run {  // ~300 DPI at letter size
                                callback?.onWriteFailed("Failed to render page")
                                return@withContext
                            }

                            val outputStream = android.os.ParcelFileDescriptor.AutoCloseOutputStream(destination)
                            outputStream.use { output ->
                                val attrs = printAttributes ?: android.print.PrintAttributes.Builder().build()
                                val pdfDocument = android.print.pdf.PrintedPdfDocument(context, attrs)
                                val pageInfo = pdfDocument.startPage(0)
                                val canvas = pageInfo.canvas

                                val pageW = canvas.width.toFloat()
                                val pageH = canvas.height.toFloat()
                                val scaleX = pageW / bitmap.width
                                val scaleY = pageH / bitmap.height
                                val s = minOf(scaleX, scaleY)
                                val drawW = bitmap.width * s
                                val drawH = bitmap.height * s
                                val ox = (pageW - drawW) / 2f
                                val oy = (pageH - drawH) / 2f

                                canvas.drawBitmap(bitmap, ox, oy, null)
                                pdfDocument.finishPage(pageInfo)
                                pdfDocument.writeTo(output)
                                pdfDocument.close()
                                bitmap.recycle()
                            }
                            callback?.onWriteFinished(arrayOf(android.print.PageRange(0, 0)))
                        } catch (e: Exception) {
                            android.util.Log.w("PDFReaderVM", "Print failed: ${e.message}")
                            callback?.onWriteFailed(e.message)
                        }
                    }
                }
            }
        }, null)
    }

    /**
     * Print all pages of the document via Android's [PrintManager] system service.
     * Uses [PrintedPdfDocument] to render each page as a PDF page within a single
     * print job, then submits through the system print dialog.
     *
     * Pages are rendered LAZILY inside [onWrite] — only the pages being written
     * are rendered at 300 DPI, preventing OOM on large documents.
     * Falls back to single-page [PrintHelper] if the document has only one page.
     */
    fun printDocument(context: android.content.Context) {
        if (renderer.documentHandle == 0L || _pageCount.value == 0) return

        val totalPages = _pageCount.value

        // Single page — use the simple PrintHelper path
        if (totalPages == 1) {
            printCurrentPage(context)
            return
        }

        // Multi-page — use PrintManager + PrintDocumentAdapter with LAZY rendering
        val printManager = context.getSystemService(android.content.Context.PRINT_SERVICE) as? android.print.PrintManager
        if (printManager == null) {
            android.util.Log.w("PDFReaderVM", "PrintManager not available")
            return
        }

        val jobName = java.io.File(currentDocumentPath).name.ifBlank { "PDF Document" }

        printManager.print(jobName, object : android.print.PrintDocumentAdapter() {
            private var printAttributes: android.print.PrintAttributes? = null

            override fun onLayout(
                oldAttributes: android.print.PrintAttributes?,
                newAttributes: android.print.PrintAttributes?,
                cancellationSignal: android.os.CancellationSignal?,
                callback: android.print.PrintDocumentAdapter.LayoutResultCallback?,
                metadata: android.os.Bundle?
            ) {
                printAttributes = newAttributes
                callback?.onLayoutFinished(
                    android.print.PrintDocumentInfo.Builder(jobName)
                        .setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(totalPages)
                        .build(),
                    oldAttributes != newAttributes
                )
            }

            override fun onWrite(
                pageRanges: Array<out android.print.PageRange>?,
                destination: android.os.ParcelFileDescriptor?,
                cancellationSignal: android.os.CancellationSignal?,
                callback: android.print.PrintDocumentAdapter.WriteResultCallback?
            ) {
                viewModelScope.launch {
                    withContext(Dispatchers.IO) {
                        try {
                            val outputStream = android.os.ParcelFileDescriptor.AutoCloseOutputStream(destination)
                            outputStream.use { output ->
                                val attrs = printAttributes ?: android.print.PrintAttributes.Builder().build()
                                val pdfDocument = android.print.pdf.PrintedPdfDocument(context, attrs)

                                // Determine which pages to render from the requested ranges
                                val pagesToRender = mutableSetOf<Int>()
                                for (range in pageRanges ?: arrayOf(android.print.PageRange(0, totalPages - 1))) {
                                    for (p in range.start.coerceAtLeast(0)..range.end.coerceAtMost(totalPages - 1)) {
                                        pagesToRender.add(p)
                                    }
                                }

                                for (pageIndex in pagesToRender.sorted()) {
                                    if (cancellationSignal?.isCanceled == true) break

                                    // Render this ONE page at 300 DPI lazily
                                    val size = renderer.getPageSize(pageIndex)
                                    if (size.first <= 0 || size.second <= 0) continue
                                    val scale = 300f / 72f
                                    val w = (size.first * scale).toInt().coerceIn(100, 4096)
                                    val h = (size.second * scale).toInt().coerceIn(100, 4096)
                                    val bitmap = renderer.renderPage(pageIndex, w, h) ?: continue

                                    val pageInfo = pdfDocument.startPage(pageIndex)
                                    val canvas = pageInfo.canvas

                                    // Scale bitmap to fit the printed page while preserving aspect ratio
                                    val pageW = canvas.width.toFloat()
                                    val pageH = canvas.height.toFloat()
                                    val scaleX = pageW / bitmap.width
                                    val scaleY = pageH / bitmap.height
                                    val s = minOf(scaleX, scaleY)
                                    val drawW = bitmap.width * s
                                    val drawH = bitmap.height * s
                                    val offsetX = (pageW - drawW) / 2f
                                    val offsetY = (pageH - drawH) / 2f

                                    canvas.drawBitmap(bitmap, offsetX, offsetY, null)
                                    pdfDocument.finishPage(pageInfo)
                                    bitmap.recycle()
                                }

                                pdfDocument.writeTo(output)
                                pdfDocument.close()
                            }
                            callback?.onWriteFinished(
                                pageRanges?.map {
                                    android.print.PageRange(it.start, it.end)
                                }?.toTypedArray()
                                    ?: arrayOf(android.print.PageRange(0, totalPages - 1))
                            )
                        } catch (e: Exception) {
                            android.util.Log.w("PDFReaderVM", "Print write failed: ${e.message}")
                            callback?.onWriteFailed(e.message)
                        }
                    }
                }
            }
        }, null)
    }

    /** Export the current page as a PNG byte array. Returns null on failure. */
    suspend fun exportCurrentPageAsPng(): ByteArray? = withContext(Dispatchers.IO) {
        val page = _currentPage.value
        val handle = renderer.documentHandle
        if (handle == 0L) return@withContext null

        val size = renderer.getPageSize(page)
        if (size.first <= 0 || size.second <= 0) return@withContext null

        // Render at screen resolution
        val w = (size.first * _zoom.value).toInt().coerceIn(100, 4096)
        val h = (size.second * _zoom.value).toInt().coerceIn(100, 4096)

        val bitmap = renderer.renderPage(page, w, h) ?: return@withContext null
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)
        stream.toByteArray()
    }

    /** Export the full document as a new PDF to a temp file. Returns the file path or null. */
    suspend fun exportDocumentAsPdf(): String? = withContext(Dispatchers.IO) {
        val handle = renderer.documentHandle
        if (handle == 0L) return@withContext null

        val cacheDir = com.pdfallrounder.app.PDFAllRounderApp.instance.cacheDir
        val outFile = java.io.File(cacheDir, "shared_document_${System.currentTimeMillis()}.pdf")
        val success = PDFBridge.nativeExportPages(
            handle,
            IntArray(renderer.pageCount) { it },
            outFile.absolutePath
        )
        if (success) outFile.absolutePath else null
    }

    /** Extract the full document text via PDFium (used by Word/Text export). */
    private suspend fun extractFullDocumentText(): String = withContext(Dispatchers.IO) {
        val handle = renderer.documentHandle
        if (handle == 0L) return@withContext ""
        val sb = StringBuilder()
        for (page in 0 until renderer.pageCount) {
            val tp = PDFBridge.nativeLoadTextPage(handle, page)
            if (tp != 0L) {
                try {
                    sb.append(PDFBridge.nativeGetPageText(tp)).append('\n')
                } finally {
                    PDFBridge.nativeCloseTextPage(tp)
                }
            }
        }
        sb.toString()
    }

    /** Export the full document as a .docx (text-based conversion). Returns the file path or null. */
    suspend fun exportDocumentAsWord(): String? = withContext(Dispatchers.IO) {
        val text = extractFullDocumentText()
        if (text.isBlank()) return@withContext null
        val base = java.io.File(currentDocumentPath).nameWithoutExtension.ifBlank { "document" }
        val outFile = java.io.File(
            com.pdfallrounder.app.PDFAllRounderApp.instance.cacheDir,
            "${base}_${System.currentTimeMillis()}.docx"
        )
        if (com.pdfallrounder.app.data.document.WordExportUtil.exportDocx(text, outFile)) {
            outFile.absolutePath
        } else null
    }

    /** Export the full document text as a .txt file. Returns the file path or null. */
    suspend fun exportDocumentAsText(): String? = withContext(Dispatchers.IO) {
        val text = extractFullDocumentText()
        if (text.isBlank()) return@withContext null
        val base = java.io.File(currentDocumentPath).nameWithoutExtension.ifBlank { "document" }
        val outFile = java.io.File(
            com.pdfallrounder.app.PDFAllRounderApp.instance.cacheDir,
            "${base}_${System.currentTimeMillis()}.txt"
        )
        outFile.writeText(text)
        outFile.absolutePath
    }

    // ── Text Reflow Mode ──

    private val _isReflowActive = MutableStateFlow(false)
    val isReflowActive: StateFlow<Boolean> = _isReflowActive.asStateFlow()

    private val _reflowLines = MutableStateFlow<List<ReflowLine>>(emptyList())
    val reflowLines: StateFlow<List<ReflowLine>> = _reflowLines.asStateFlow()

    private val _isReflowing = MutableStateFlow(false)
    val isReflowing: StateFlow<Boolean> = _isReflowing.asStateFlow()

    /** Toggle text reflow mode on/off. */
    fun toggleReflow() {
        if (_isReflowActive.value) {
            _isReflowActive.value = false
            _reflowLines.value = emptyList()
        } else {
            _isReflowActive.value = true
            reflowCurrentPage()
        }
    }

    /** Extract text lines with font sizes and process them for flowing layout. */
    private fun reflowCurrentPage() {
        viewModelScope.launch {
            _isReflowing.value = true
            val lines = withContext(Dispatchers.IO) {
                val docHandle = renderer.documentHandle
                if (docHandle == 0L) return@withContext emptyList<ReflowLine>()

                val raw = PDFBridge.nativeGetTextLines(docHandle, _currentPage.value)
                    ?: return@withContext emptyList()

                // Raw is [text, fontSize, text, fontSize, ...]
                // Blank text + "0" fontSize indicates paragraph break
                val result = mutableListOf<ReflowLine>()

                for (i in 0 until raw.size step 2) {
                    val text = raw[i]
                    val fontSize = raw.getOrNull(i + 1)?.toFloatOrNull() ?: 0f

                    if (text.isEmpty() && fontSize == 0f) {
                        // Paragraph break marker
                        result.add(ReflowLine("", 0f, isParagraphBreak = true))
                    } else if (text.isNotBlank()) {
                        // Merge consecutive runs with similar font size
                        // that are on the same thought (no punctuation break)
                        val lastIdx = result.lastIndex
                        if (lastIdx >= 0) {
                            val last = result[lastIdx]
                            val fontSizeDiff = kotlin.math.abs(last.fontSize - fontSize)
                            if (fontSizeDiff <= 1f && !last.isParagraphBreak) {
                                // Merge with previous line
                                val merged = last.text + " " + text.trim()
                                result[lastIdx] = ReflowLine(merged, last.fontSize)
                                continue
                            }
                        }
                        result.add(ReflowLine(text.trim(), fontSize))
                    }
                }

                // Detect headings: lines with fontSize > 1.4x the median font size
                val sizes = result.filter { !it.isParagraphBreak }.map { it.fontSize }
                val medianSize = sizes.sorted().let {
                    if (it.isEmpty()) 12f else it[it.size / 2]
                }
                val headingThreshold = medianSize * 1.4f

                result.map { line ->
                    if (!line.isParagraphBreak && line.text.isNotBlank() && line.fontSize >= headingThreshold) {
                        line.copy(fontSize = line.fontSize.coerceAtMost(24f))  // cap heading size
                    } else line
                }
            }
            _reflowLines.value = lines
            _isReflowing.value = false
        }
    }

    /** Re-extract text when navigating pages in reflow mode. */
    private fun refreshReflowIfActive() {
        if (_isReflowActive.value) reflowCurrentPage()
    }

    // ── Metadata ──

    private val _metadata = MutableStateFlow<Metadata?>(null)
    val metadata: StateFlow<Metadata?> = _metadata.asStateFlow()

    private fun loadMetadata() {
        viewModelScope.launch {
            val meta = withContext(Dispatchers.IO) {
                val handle = renderer.documentHandle
                if (handle == 0L) return@withContext null
                val raw = PDFBridge.nativeGetMetadata(handle) ?: return@withContext null
                Metadata(
                    title = raw.getOrNull(0)?.ifBlank { null },
                    author = raw.getOrNull(1)?.ifBlank { null },
                    subject = raw.getOrNull(2)?.ifBlank { null },
                    keywords = raw.getOrNull(3)?.ifBlank { null }
                )
            }
            _metadata.value = meta
        }
    }

    // ── Text-to-Speech ──

    private val ttsEngine: TTSEngine? by lazy {
        if (PDFAllRounderApp.isReady) {
            TTSEngine(PDFAllRounderApp.instance).apply {
                onUtteranceCompleted = {
                    // Auto-advance to next page when current page finishes
                    if (_pageCount.value > 0 && _currentPage.value < _pageCount.value - 1) {
                        nextPageAndSpeak()
                    } else {
                        _isSpeaking.value = false
                    }
                }
            }
        } else {
            null  // App not initialised (e.g. unit tests) — TTS unavailable
        }
    }

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speechSpeed = MutableStateFlow(1.0f)
    val speechSpeed: StateFlow<Float> = _speechSpeed.asStateFlow()

    /** Speak the current page text aloud. */
    fun speakCurrentPage() {
        val text = _pageText.value
        if (text.isBlank()) return
        _isSpeaking.value = true
        ttsEngine?.speak(text)
    }

    /** Go to next page and automatically speak its text after loading. */
    private fun nextPageAndSpeak() {
        val next = _currentPage.value + 1
        if (next < 0 || next >= renderer.pageCount) return
        _currentPage.value = next
        viewModelScope.launch {
            renderCurrentPage()
            loadPageText()
            // Only speak after text has finished loading
            speakCurrentPage()
        }
    }

    /** Stop any ongoing speech. */
    fun stopSpeaking() {
        ttsEngine?.stop()
        _isSpeaking.value = false
    }

    /** Toggle play/pause of current page speech. */
    fun toggleSpeech() {
        if (_isSpeaking.value) {
            stopSpeaking()
        } else {
            speakCurrentPage()
        }
    }

    /** Set the speech rate (0.5–2.0). */
    fun setSpeechSpeed(rate: Float) {
        _speechSpeed.value = rate.coerceIn(0.5f, 2.0f)
        ttsEngine?.setSpeed(rate)
    }

    // ── Lifecycle ──

    override fun onCleared() {
        super.onCleared()
        // Close all cached text pages
        synchronized(textPageHandles) {
            textPageHandles.values.forEach { PDFBridge.nativeCloseTextPage(it) }
            textPageHandles.clear()
        }
        // Recycle all bitmap caches — safe here because no Compose frame is
        // drawing once the ViewModel (and its screen) is destroyed.
        synchronized(pageBitmapCache) {
            pageBitmapCache.values.forEach { it.recycle() }
            pageBitmapCache.clear()
        }
        thumbnailCache.values.forEach { it.recycle() }
        thumbnailCache.clear()
        _extractedImages.value.forEach { it.bitmap.recycle() }
        ttsEngine?.shutdown()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            renderer.releaseAllPages()
            renderer.close()
        }
    }

    // ── Internals ──

    private suspend fun renderCurrentPage(
        widthPx: Int = 0,
        heightPx: Int = 0
    ) {
        val page = _currentPage.value
        val cached = cachedPageBitmap(page)
        if (cached != null) {
            _pageBitmap.value = cached
            preloadAdjacentPages()
            return
        }

        _isLoading.value = true
        try {
            val size = renderer.getPageSize(page)
            val scale = _zoom.value
            // Ensure width and height are at least 1 to avoid crash
            val w = if (widthPx > 0) widthPx else (size.first * scale).toInt().coerceAtLeast(1)
            val h = if (heightPx > 0) heightPx else (size.second * scale).toInt().coerceAtLeast(1)
            
            val bitmap = renderer.renderPage(page, w, h)
            if (bitmap != null) {
                cachePageBitmap(page, bitmap)
            }
            _pageBitmap.value = bitmap
            preloadAdjacentPages()
        } catch (e: Exception) {
            _error.value = e.message
        } finally {
            _isLoading.value = false
        }
    }

    private fun preloadAdjacentPages() {
        val total = _pageCount.value
        if (total <= 1) return
        val current = _currentPage.value
        val neighbors = listOf(current + 1, current - 1).filter { it in 0 until total }
        viewModelScope.launch(Dispatchers.IO) {
            for (p in neighbors) {
                if (!isPageCached(p)) {
                    val size = renderer.getPageSize(p)
                    val scale = _zoom.value
                    val w = (size.first * scale).toInt().coerceAtLeast(1)
                    val h = (size.second * scale).toInt().coerceAtLeast(1)
                    val bmp = renderer.renderPage(p, w, h)
                    if (bmp != null) {
                        cachePageBitmap(p, bmp)
                    }
                }
            }
        }
    }

    private suspend fun loadPageText() {
        val text = withContext(Dispatchers.IO) {
            val tp = getOrLoadTextPage(_currentPage.value)
            if (tp == 0L) return@withContext ""
            PDFBridge.nativeGetPageText(tp)
        }
        _pageText.value = text
    }

    private fun getOrLoadTextPage(pageIndex: Int): Long {
        return synchronized(textPageHandles) {
            textPageHandles.getOrPut(pageIndex) {
                PDFBridge.nativeLoadTextPage(renderer.documentHandle, pageIndex)
            }
        }
    }
}
