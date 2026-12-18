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

    /** True after a delete, rotate or reorder that has not been saved yet. */
    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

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
                _hasUnsavedChanges.value = false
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

    /**
     * Delete selected pages from the open document.
     *
     * Edits stay in memory until [save]; reopening the file here would throw them away.
     * Surviving pages keep their on-screen order and rotation, and their indices are
     * shifted down to match the document after the deletion.
     */
    fun deleteSelectedPages() {
        val selected = _selectedPages.value
        if (selected.isEmpty()) return
        if (selected.size >= _pages.value.size) {
            _statusMessage.value = "A PDF must keep at least one page"
            return
        }

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // No page handle may be loaded or in use while pages are removed.
                renderer.withExclusiveDocument { doc ->
                    // Delete from last to first to preserve indices
                    for (pageIdx in selected.sortedDescending()) {
                        NativePdfBridge.nativeDeletePage(doc, pageIdx)
                    }
                }
            }
            val remapped = remapAfterDelete(_pages.value, selected)
            if (remapped.size == renderer.pageCount) {
                _pages.value = remapped
            } else {
                // A native delete failed part-way: show what the document really holds.
                _pages.value = (0 until renderer.pageCount).map { PageItem(index = it) }
                loadThumbnails()
            }
            _selectedPages.value = emptySet()
            _hasUnsavedChanges.value = true
            _statusMessage.value = "${selected.size} page(s) deleted"
        }
    }

    /** Rotate a page by [degrees] (90, 180, 270). */
    fun rotatePage(pageIndex: Int, degrees: Int) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // Drop the cached page handle so the thumbnail is drawn with the new rotation.
                renderer.withExclusiveDocument { doc ->
                    NativePdfBridge.nativeRotatePage(doc, pageIndex, degrees)
                }
            }
            _hasUnsavedChanges.value = true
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

    /**
     * Save every delete, rotate and reorder back to the original file.
     *
     * If the order is unchanged the whole document is saved, which keeps bookmarks, form
     * fields and metadata. A new order needs the pages copied into a new document in that
     * order. Either way the native side writes a temp file and renames it over the
     * original, so a failed save never damages the user's PDF.
     */
    fun save(onComplete: (Boolean) -> Unit) {
        val order = _pages.value.map { it.index }
        if (order.isEmpty()) return
        viewModelScope.launch {
            _statusMessage.value = "Saving changes..."
            val path = documentPath
            val ok = withContext(Dispatchers.IO) {
                renderer.withExclusiveDocument { doc ->
                    if (doc == 0L) false
                    else if (order == order.indices.toList()) NativePdfBridge.nativeSaveCopy(doc, path)
                    else NativePdfBridge.nativeExportPages(doc, order.toIntArray(), path)
                }
            }
            if (ok) _hasUnsavedChanges.value = false
            _statusMessage.value = if (ok) "Saved" else "Save failed. Your original file was not changed."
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
        _hasUnsavedChanges.value = true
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
        _hasUnsavedChanges.value = true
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

    internal companion object {
        /**
         * Remove [deleted] page indices from [items] and shift the remaining indices
         * down by the number of deleted pages before each one. On-screen order and
         * rotation are kept.
         */
        fun remapAfterDelete(items: List<PageItem>, deleted: Set<Int>): List<PageItem> {
            val sortedDeleted = deleted.sorted()
            return items
                .filter { it.index !in deleted }
                .map { item -> item.copy(index = item.index - sortedDeleted.count { it < item.index }) }
        }
    }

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
