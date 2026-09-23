package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.document.SafePath
import com.pdfallrounder.app.data.repository.DocumentRepositoryImpl
import com.pdfallrounder.app.data.repository.IDocumentRepository
import com.pdfallrounder.app.data.repository.PdfMergeSplitRepository
import com.pdfallrounder.app.data.repository.PdfMergeSplitRepositoryImpl
import com.pdfallrounder.app.domain.model.PDFDocument
import com.pdfallrounder.app.presentation.InAppReviewManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MergeSplitTab { MERGE, SPLIT }

data class PageRange(val startPage: Int, val endPage: Int) {
    /** Human-readable label: "Page 1" for single page, "Pages 1-3" for range. */
    val label: String
        get() = if (startPage == endPage) "Page ${startPage + 1}"
                else "Pages ${startPage + 1}-${endPage + 1}"
}

data class SplitOutput(val range: PageRange, val outputPath: String = "", val isComplete: Boolean = false)

data class MergeSplitUiState(
    val activeTab: MergeSplitTab = MergeSplitTab.MERGE,
    // Merge state
    val selectedDocPaths: List<String> = emptyList(),
    val mergeOutputPath: String = "",
    val isMerging: Boolean = false,
    val mergeResult: String = "",
    val mergeSucceeded: Boolean = false,
    // Split state
    val splitSourcePath: String = "",
    val splitSourcePageCount: Int = 0,
    val splitOutputs: List<SplitOutput> = emptyList(),
    val isSplitting: Boolean = false,
    val splitResult: String = "",
    val splitSucceeded: Boolean = false
)

/**
 * Robust ViewModel for Merge and Split operations following Clean Architecture.
 */
class MergeSplitViewModel(
    application: Application,
    private val repository: PdfMergeSplitRepository = PdfMergeSplitRepositoryImpl()
) : AndroidViewModel(application) {

    private val documentRepository: IDocumentRepository by lazy {
        val app = getApplication<PDFAllRounderApp>()
        DocumentRepositoryImpl(app.database.pdfDao())
    }

    private val _uiState = MutableStateFlow(MergeSplitUiState())
    val uiState: StateFlow<MergeSplitUiState> = _uiState.asStateFlow()

    val allDocuments: StateFlow<List<PDFDocument>> = documentRepository.allDocumentsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setTab(tab: MergeSplitTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
    }

    // ── Merge ──

    fun toggleDocSelection(path: String) {
        val current = _uiState.value.selectedDocPaths
        val next = if (path in current) current - path else current + path
        _uiState.value = _uiState.value.copy(selectedDocPaths = next)
    }

    fun setMergeOutputPath(path: String) {
        _uiState.value = _uiState.value.copy(mergeOutputPath = path)
    }

    fun addMergeSource(path: String) {
        val current = _uiState.value.selectedDocPaths
        if (path !in current) {
            _uiState.value = _uiState.value.copy(selectedDocPaths = current + path)
        }
    }

    fun removeMergeSource(path: String) {
        _uiState.value = _uiState.value.copy(
            selectedDocPaths = _uiState.value.selectedDocPaths.filter { it != path }
        )
    }

    fun mergeDocuments() {
        mergeDocuments(_uiState.value.mergeOutputPath)
    }

    fun mergeDocuments(outputPath: String) {
        val paths = _uiState.value.selectedDocPaths
        if (paths.size < 2) {
            _uiState.value = _uiState.value.copy(mergeResult = "Select at least 2 files")
            return
        }

        // SECURITY (CWE-22): Validate output path stays within a safe directory.
        val safeOutput = if (paths.isNotEmpty()) {
            val parentDir = java.io.File(paths.first()).parent ?: ""
            SafePath.sanitizeOutputPath(outputPath, java.io.File(parentDir))
        } else {
            SafePath.sanitizeOutputPath(outputPath, java.io.File("."))
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMerging = true, mergeResult = "")
            
            repository.mergeDocuments(paths, safeOutput)
                .onSuccess {
                    InAppReviewManager.maybeLaunchReview()
                    _uiState.value = _uiState.value.copy(
                        isMerging = false,
                        mergeSucceeded = true,
                        mergeResult = "Merged successfully",
                        selectedDocPaths = emptyList()
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isMerging = false,
                        mergeSucceeded = false,
                        mergeResult = "Merge failed: ${e.localizedMessage}"
                    )
                }
        }
    }

    // ── Split ──

    fun selectSplitSource(path: String) {
        viewModelScope.launch {
            repository.getPageCount(path)
                .onSuccess { pageCount ->
                    _uiState.value = _uiState.value.copy(
                        splitSourcePath = path,
                        splitSourcePageCount = pageCount,
                        splitOutputs = (0 until pageCount).map { i ->
                            SplitOutput(range = PageRange(i, i))
                        }
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(splitResult = "Error: ${e.localizedMessage}")
                }
        }
    }

    fun updateSplitRange(index: Int, startPage: Int, endPage: Int) {
        val outputs = _uiState.value.splitOutputs.toMutableList()
        if (index in outputs.indices) {
            outputs[index] = outputs[index].copy(range = PageRange(startPage, endPage))
            _uiState.value = _uiState.value.copy(splitOutputs = outputs)
        }
    }

    fun addSplitOutput() {
        val outputs = _uiState.value.splitOutputs + SplitOutput(range = PageRange(0, 0))
        _uiState.value = _uiState.value.copy(splitOutputs = outputs)
    }

    fun removeSplitOutput(index: Int) {
        val outputs = _uiState.value.splitOutputs.toMutableList()
        if (index in outputs.indices && outputs.size > 1) {
            outputs.removeAt(index)
            _uiState.value = _uiState.value.copy(splitOutputs = outputs)
        }
    }

    fun generateSplitOutputs(outputDir: String, baseName: String) {
        val state = _uiState.value
        val cleanBase = SafePath.sanitizeFileName(baseName).ifBlank { "output" }
        val outputs = state.splitOutputs.map { out ->
            val ext = ".pdf"
            val fileName = if (out.range.startPage == out.range.endPage)
                "${cleanBase}_page_${out.range.startPage + 1}$ext"
            else
                "${cleanBase}_pages_${out.range.startPage + 1}_to_${out.range.endPage + 1}$ext"
            out.copy(outputPath = SafePath.joinOutputPath(outputDir, fileName))
        }
        _uiState.value = state.copy(splitOutputs = outputs)
    }

    fun splitDocument() {
        val state = _uiState.value
        val srcPath = state.splitSourcePath
        if (srcPath.isBlank() || state.splitOutputs.any { it.outputPath.isBlank() }) {
            _uiState.value = state.copy(splitResult = "Select a source document and set output paths")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSplitting = true, splitResult = "")
            
            val ranges = state.splitOutputs.map { (it.range.startPage..it.range.endPage).toList().toIntArray() }
            val paths = state.splitOutputs.map { it.outputPath }
            
            repository.splitDocument(srcPath, ranges, paths)
                .onSuccess {
                    InAppReviewManager.maybeLaunchReview()
                    _uiState.value = _uiState.value.copy(
                        isSplitting = false,
                        splitSucceeded = true,
                        splitResult = "Split into ${state.splitOutputs.size} files"
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isSplitting = false,
                        splitResult = "Split failed: ${e.localizedMessage}"
                    )
                }
        }
    }

    companion object {
        /** Factory that creates [MergeSplitViewModel] with just an [Application]. */
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: androidx.lifecycle.viewmodel.CreationExtras): T {
                val application = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                return MergeSplitViewModel(application) as T
            }
        }
    }
}
