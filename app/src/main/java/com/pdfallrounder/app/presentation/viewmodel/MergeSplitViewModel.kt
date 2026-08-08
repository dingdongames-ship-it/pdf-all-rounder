package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.document.SafePath
import com.pdfallrounder.app.data.repository.PDFRepository
import com.pdfallrounder.app.domain.model.PDFDocument
import com.pdfallrounder.app.native.PDFBridge
import com.pdfallrounder.app.presentation.InAppReviewManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A page range for splitting: startPage and endPage (inclusive, zero-based). */
data class PageRange(
    val startPage: Int,
    val endPage: Int
) {
    val label: String get() = if (startPage == endPage) "Page ${startPage + 1}" else "Pages ${startPage + 1}-${endPage + 1}"
}

/** Represents one output file in a split operation. */
data class SplitOutput(
    val range: PageRange,
    val outputPath: String = "",
    val isComplete: Boolean = false
)

/** Tab in the merge/split UI. */
enum class MergeSplitTab { MERGE, SPLIT }

data class MergeSplitUiState(
    val activeTab: MergeSplitTab = MergeSplitTab.MERGE,
    val selectedDocPaths: Set<String> = emptySet(),
    val mergeOutputPath: String = "",
    val isMerging: Boolean = false,
    val mergeSucceeded: Boolean = false,
    val mergeResult: String = "",
    // Split state
    val splitSourcePath: String = "",
    val splitSourcePageCount: Int = 0,
    val splitOutputs: List<SplitOutput> = emptyList(),
    val isSplitting: Boolean = false,
    val splitSucceeded: Boolean = false,
    val splitResult: String = ""
)

class MergeSplitViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: PDFRepository by lazy {
        val app = getApplication<PDFAllRounderApp>()
        PDFRepository(app.database.pdfDao(), app.database.bookmarkDao(), app.database.trashDao())
    }

    val allDocuments: StateFlow<List<PDFDocument>> = repository.allDocumentsFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _uiState = MutableStateFlow(MergeSplitUiState())
    val uiState: StateFlow<MergeSplitUiState> = _uiState.asStateFlow()

    // ── Tab ──

    fun setTab(tab: MergeSplitTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
    }

    // ── Merge: document selection ──

    fun toggleDocSelection(path: String) {
        val current = _uiState.value.selectedDocPaths.toMutableSet()
        if (current.contains(path)) current.remove(path) else current.add(path)
        _uiState.value = _uiState.value.copy(selectedDocPaths = current)
    }

    fun setMergeOutputPath(path: String) {
        _uiState.value = _uiState.value.copy(mergeOutputPath = path)
    }

    /** Execute the merge operation. */
    fun mergeDocuments() {
        val state = _uiState.value
        val paths = state.selectedDocPaths.toList()
        val rawOutputPath = state.mergeOutputPath
        if (paths.size < 2 || rawOutputPath.isBlank()) {
            _uiState.value = state.copy(mergeResult = "Select at least 2 documents and an output path")
            return
        }

        // Rule 3 hardening: normalize the output path so it cannot escape
        // the intended directory via "../" or illegal filename characters.
        val parent = java.io.File(rawOutputPath).parent
        val name = java.io.File(rawOutputPath).name
        val outputPath = SafePath.joinOutputPath(parent ?: "", name)
        if (outputPath.isBlank()) {
            _uiState.value = state.copy(mergeResult = "Invalid output path")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMerging = true, mergeResult = "")
            val ok = withContext(Dispatchers.IO) {
                PDFBridge.nativeMergeDocuments(paths.toTypedArray(), outputPath)
            }
            if (ok) InAppReviewManager.maybeLaunchReview()
            _uiState.value = _uiState.value.copy(
                isMerging = false,
                mergeSucceeded = ok,
                mergeResult = if (ok) "Merged ${paths.size} files → $outputPath" else "Merge failed"
            )
        }
    }

    // ── Split ──

    /** Select a source document for splitting. Loads page count. */
    fun selectSplitSource(path: String) {
        viewModelScope.launch {
            val pageCount = withContext(Dispatchers.IO) {
                val handle = PDFBridge.nativeOpenDocument(path)
                if (handle == 0L) 0 else {
                    val count = PDFBridge.nativeGetPageCount(handle)
                    PDFBridge.nativeCloseDocument(handle)
                    count
                }
            }
            _uiState.value = _uiState.value.copy(
                splitSourcePath = path,
                splitSourcePageCount = pageCount,
                // Default: one range per page
                splitOutputs = (0 until pageCount).map { i ->
                    SplitOutput(range = PageRange(i, i))
                }
            )
        }
    }

    /** Update a split output range. */
    fun updateSplitRange(index: Int, startPage: Int, endPage: Int) {
        val outputs = _uiState.value.splitOutputs.toMutableList()
        if (index in outputs.indices) {
            outputs[index] = outputs[index].copy(range = PageRange(startPage, endPage))
            _uiState.value = _uiState.value.copy(splitOutputs = outputs)
        }
    }

    /** Add a new empty split output slot. */
    fun addSplitOutput() {
        val outputs = _uiState.value.splitOutputs + SplitOutput(range = PageRange(0, 0))
        _uiState.value = _uiState.value.copy(splitOutputs = outputs)
    }

    /** Remove a split output slot. */
    fun removeSplitOutput(index: Int) {
        val outputs = _uiState.value.splitOutputs.toMutableList()
        if (index in outputs.indices && outputs.size > 1) {
            outputs.removeAt(index)
            _uiState.value = _uiState.value.copy(splitOutputs = outputs)
        }
    }

    /** Generate split output filenames based on source file name and directory. */
    fun generateSplitOutputs(outputDir: String, baseName: String) {
        val state = _uiState.value
        // Rule 3 hardening: sanitize the user-typed directory and source
        // base name so generated paths cannot traverse outside the folder.
        val cleanBase = SafePath.sanitizeFileName(baseName).ifBlank { "output" }
        val outputs = state.splitOutputs.mapIndexed { i, out ->
            val ext = ".pdf"
            val fileName = if (out.range.startPage == out.range.endPage)
                "${cleanBase}_page_${out.range.startPage + 1}$ext"
            else
                "${cleanBase}_pages_${out.range.startPage + 1}_to_${out.range.endPage + 1}$ext"
            out.copy(outputPath = SafePath.joinOutputPath(outputDir, fileName))
        }
        _uiState.value = state.copy(splitOutputs = outputs)
    }

    /** Execute the split operation — exports each page range to its own file. */
    fun splitDocument() {
        val state = _uiState.value
        val srcPath = state.splitSourcePath
        if (srcPath.isBlank() || state.splitOutputs.any { it.outputPath.isBlank() }) {
            _uiState.value = state.copy(splitResult = "Select a source document and set output paths")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSplitting = true, splitResult = "")
            val ok = withContext(Dispatchers.IO) {
                val handle = PDFBridge.nativeOpenDocument(srcPath)
                if (handle == 0L) return@withContext false

                var allOk = true
                for (output in state.splitOutputs) {
                    val pages = (output.range.startPage..output.range.endPage).toList().toIntArray()
                    val exported = PDFBridge.nativeExportPages(handle, pages, output.outputPath)
                    if (!exported) {
                        android.util.Log.w("MergeSplitVM", "Split export failed for ${output.outputPath}")
                        allOk = false
                    }
                }
                PDFBridge.nativeCloseDocument(handle)
                allOk
            }
            if (ok) InAppReviewManager.maybeLaunchReview()
            _uiState.value = _uiState.value.copy(
                isSplitting = false,
                splitSucceeded = ok,
                splitResult = if (ok) "Split into ${state.splitOutputs.size} files" else "Split failed"
            )
        }
    }

    fun clearResults() {
        _uiState.value = _uiState.value.copy(mergeResult = "", splitResult = "")
    }
}
