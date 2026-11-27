package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A single page in the manager with its thumbnail bitmap. */
data class PageItem(
    val index: Int,          // current position in the document (0-based)
    val thumbnail: Bitmap? = null,
    val rotation: Int = 0    // cumulative rotation in degrees
)

/** Compact info about a page for the reorder/delete UI. */
data class PageInfo(
    val originalIndex: Int,  // original position in the document
    val label: String = ""
)

class PageManagerViewModel : ViewModel() {

    private val renderer = PDFRenderer()

    private val _pages = MutableStateFlow<List<PageItem>>(emptyList())
    val pages: StateFlow<List<PageItem>> = _pages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    /** Page indices selected for export/delete operations. */
    private val _selectedPages = MutableStateFlow<Set<Int>>(emptySet())
    val selectedPages: StateFlow<Set<Int>> = _selectedPages.asStateFlow()

    private var documentPath: String = ""

    /** Open a document and load all page thumbnails. */
    fun openDocument(path: String) {
        documentPath = path
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = renderer.open(path)
                if (result.isFailure) {
                    _statusMessage.value = "Failed to open document"
                    return@launch
                }

                val count = renderer.pageCount
                val items = (0 until count).map { PageItem(index = it) }
                _pages.value = items

                // Load thumbnails in sequence
                loadThumbnails()
                _statusMessage.value = "$count pages loaded"
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error loading document"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Delete selected pages from the document. */
    fun deleteSelectedPages() {
        val selected = _selectedPages.value.toList().sortedDescending()
        if (selected.isEmpty()) return

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // No page handle may be loaded or in use while pages are removed.
                renderer.withExclusiveDocument { doc ->
                    // Delete from last to first to preserve indices
                    for (pageIdx in selected) {
                        NativePdfBridge.nativeDeletePage(doc, pageIdx)
                    }
                }
            }
            // Reload the document to refresh state
            val path = documentPath
            openDocument(path)
            _selectedPages.value = emptySet()
            _statusMessage.value = "${selected.size} page(s) deleted"
        }
    }

    /** Rotate a page by [degrees] (90, 180, 270). */
    fun rotatePage(pageIndex: Int, degrees: Int) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                NativePdfBridge.nativeRotatePage(renderer.documentHandle, pageIndex, degrees)
            }
            // Reload thumbnail for the rotated page
            val items = _pages.value.toMutableList()
            val idx = items.indexOfFirst { it.index == pageIndex }
            if (idx >= 0) {
                val newRotation = (items[idx].rotation + degrees) % 360
                items[idx] = items[idx].copy(rotation = newRotation, thumbnail = null)
                _pages.value = items
            }
            loadSingleThumbnail(pageIndex)
            _statusMessage.value = "Page rotated ${degrees}°"
        }
    }

    /** Export selected pages to a new PDF at [outputPath]. */
    fun exportSelectedPages(outputPath: String, onComplete: (Boolean) -> Unit) {
        val selected = _selectedPages.value.toList().sorted()
        if (selected.isEmpty()) return

        viewModelScope.launch {
            _statusMessage.value = "Exporting ${selected.size} pages..."
            val ok = withContext(Dispatchers.IO) {
                NativePdfBridge.nativeExportPages(
                    renderer.documentHandle,
                    selected.toIntArray(),
                    outputPath
                )
            }
            _statusMessage.value = if (ok) "Exported to $outputPath" else "Export failed"
            onComplete(ok)
        }
    }

    /** Save the current document state (after delete/rotate) to [outputPath]. */
    fun saveChanges(outputPath: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            _statusMessage.value = "Saving changes..."
            val ok = withContext(Dispatchers.IO) {
                NativePdfBridge.nativeSaveCopy(renderer.documentHandle, outputPath)
            }
            _statusMessage.value = if (ok) "Saved successfully" else "Save failed"
            onComplete(ok)
        }
    }

    /** Toggle selection of a page index. */
    fun togglePageSelection(pageIndex: Int) {
        val current = _selectedPages.value.toMutableSet()
        if (current.contains(pageIndex)) current.remove(pageIndex) else current.add(pageIndex)
        _selectedPages.value = current
    }

    /** Move a page one position forward (higher index). No-op if already last. */
    fun movePageForward(pageIndex: Int) {
        val items = _pages.value.toMutableList()
        val idx = items.indexOfFirst { it.index == pageIndex }
        if (idx < 0 || idx >= items.size - 1) return
        val temp = items[idx]
        items[idx] = items[idx + 1]
        items[idx + 1] = temp
        _pages.value = items
        _statusMessage.value = "Page reordered"
    }

    /** Move a page one position backward (lower index). No-op if already first. */
    fun movePageBackward(pageIndex: Int) {
        val items = _pages.value.toMutableList()
        val idx = items.indexOfFirst { it.index == pageIndex }
        if (idx <= 0) return
        val temp = items[idx]
        items[idx] = items[idx - 1]
        items[idx - 1] = temp
        _pages.value = items
        _statusMessage.value = "Page reordered"
    }

    /**
     * Save the current page order by exporting pages in the visual order
     * to [outputPath] via nativeExportPages.
     */
    fun savePageOrder(outputPath: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            _statusMessage.value = "Saving page order..."
            // Extract original indices in current visual order
            val indices = _pages.value.map { it.index }.toIntArray()
            val ok = withContext(Dispatchers.IO) {
                NativePdfBridge.nativeExportPages(
                    renderer.documentHandle,
                    indices,
                    outputPath
                )
            }
            _statusMessage.value = if (ok) "Page order saved" else "Save failed"
            onComplete(ok)
        }
    }

    /** Select all pages. */
    fun selectAllPages() {
        _selectedPages.value = _pages.value.map { it.index }.toSet()
    }

    /** Clear all selections. */
    fun clearSelection() {
        _selectedPages.value = emptySet()
    }

    override fun onCleared() {
        super.onCleared()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { renderer.close() }
    }

    // ── Internals ──

    private suspend fun loadThumbnails() {
        val count = _pages.value.size
        for (i in 0 until count) {
            loadSingleThumbnail(i)
        }
    }

    private suspend fun loadSingleThumbnail(pageIndex: Int) {
        val thumb = withContext(Dispatchers.IO) {
            val size = renderer.getPageSize(pageIndex)
            if (size.first <= 0 || size.second <= 0) return@withContext null
            // Render a small thumbnail (max 200px on longest side)
            val scale = 200.0 / maxOf(size.first, size.second)
            val w = (size.first * scale).toInt().coerceAtLeast(1)
            val h = (size.second * scale).toInt().coerceAtLeast(1)
            renderer.renderPage(pageIndex, w, h)
        }

        val items = _pages.value.toMutableList()
        val idx = items.indexOfFirst { it.index == pageIndex }
        if (idx >= 0) {
            items[idx] = items[idx].copy(thumbnail = thumb)
            _pages.value = items
        }
    }
}
