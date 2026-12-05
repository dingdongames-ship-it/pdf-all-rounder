package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.annotation.StringRes
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.document.SafePath
import com.pdfallrounder.app.data.repository.DocumentRepositoryImpl
import com.pdfallrounder.app.data.repository.IDocumentRepository
import com.pdfallrounder.app.data.repository.PdfMergeSplitRepository
import com.pdfallrounder.app.data.repository.PdfMergeSplitRepositoryImpl
import com.pdfallrounder.app.data.tools.SplitPlanner
import com.pdfallrounder.app.data.tools.ToolOutputWriter
import com.pdfallrounder.app.domain.model.PDFDocument
import com.pdfallrounder.app.presentation.InAppReviewManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MergeSplitTab { MERGE, SPLIT }

enum class SplitMode { RANGES, EVERY_N_PAGES, MAX_SIZE }

data class SplitMessage(@StringRes val resId: Int, val args: List<Any> = emptyList())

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
    /** Message for the new split modes, resolved to a string resource by the UI. */
    val splitMessage: SplitMessage? = null,
    val splitSucceeded: Boolean = false,
    val splitMode: SplitMode = SplitMode.RANGES,
    val pagesPerPart: Int = 1,
    val maxSizeMb: Int = 10,
    /** 0-based indices of pages that exceed the size limit on their own. */
    val splitOversizedPages: List<Int> = emptyList()
)

/**
 * Robust ViewModel for Merge and Split operations following Clean Architecture.
 */
class MergeSplitViewModel(
    application: Application,
    private val repository: PdfMergeSplitRepository = PdfMergeSplitRepositoryImpl(),
    private val cacheDirProvider: () -> File = { application.cacheDir },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : AndroidViewModel(application) {

    private val documentRepository: IDocumentRepository by lazy {
        val app = getApplication<PDFAllRounderApp>()
        DocumentRepositoryImpl(app.database.pdfDao())
    }

    private val _uiState = MutableStateFlow(MergeSplitUiState())
    val uiState: StateFlow<MergeSplitUiState> = _uiState.asStateFlow()

    val allDocuments: StateFlow<List<PDFDocument>> by lazy {
        documentRepository.allDocumentsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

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

    fun setSplitMode(mode: SplitMode) {
        _uiState.value = _uiState.value.copy(splitMode = mode)
    }

    fun setPagesPerPart(n: Int) {
        if (n >= 1) _uiState.value = _uiState.value.copy(pagesPerPart = n)
    }

    fun setMaxSizeMb(mb: Int) {
        if (mb >= 1) _uiState.value = _uiState.value.copy(maxSizeMb = mb)
    }

    /** Split for the EVERY_N_PAGES and MAX_SIZE modes; parts are named "<name> (part i of n).pdf" in [outputDir]. */
    fun splitByMode(outputDir: String) {
        val state = _uiState.value
        val srcPath = state.splitSourcePath
        if (srcPath.isBlank() || outputDir.isBlank() || state.splitSourcePageCount < 1) {
            _uiState.value = state.copy(splitMessage = SplitMessage(R.string.split_select_source_first))
            return
        }
        if (state.splitMode == SplitMode.RANGES) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSplitting = true, splitResult = "", splitMessage = null, splitSucceeded = false, splitOversizedPages = emptyList()
            )
            try {
                val displayName = File(srcPath).name
                val outcome = withContext(ioDispatcher) {
                    if (state.splitMode == SplitMode.EVERY_N_PAGES) {
                        val parts = SplitPlanner.byPageCount(state.splitSourcePageCount, state.pagesPerPart)
                        exportParts(srcPath, File(outputDir), displayName, parts).map { it to emptyList<Int>() }
                    } else {
                        splitToMaxSize(srcPath, File(outputDir), displayName, state.maxSizeMb)
                    }
                }
                outcome
                    .onSuccess { (outputs, oversized) ->
                        InAppReviewManager.maybeLaunchReview()
                        _uiState.value = _uiState.value.copy(
                            isSplitting = false,
                            splitSucceeded = true,
                            splitOutputs = outputs,
                            splitOversizedPages = oversized,
                            splitMessage = SplitMessage(R.string.split_done_files, listOf(outputs.size))
                        )
                    }
                    .onFailure { e ->
                        _uiState.value = _uiState.value.copy(
                            isSplitting = false,
                            splitMessage = SplitMessage(R.string.split_failed, listOf(e.localizedMessage ?: ""))
                        )
                    }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSplitting = false,
                    splitMessage = SplitMessage(R.string.split_failed, listOf(e.localizedMessage ?: ""))
                )
            }
        }
    }

    private suspend fun exportParts(
        srcPath: String,
        dir: File,
        displayName: String,
        parts: List<IntRange>
    ): Result<List<SplitOutput>> {
        val paths = parts.indices.map { i ->
            ToolOutputWriter.targetFor(dir, displayName, "split", i + 1, parts.size).absolutePath
        }
        return repository.splitDocument(srcPath, parts.map { it.toList().toIntArray() }, paths)
            .map { parts.mapIndexed { i, r -> SplitOutput(PageRange(r.first, r.last), paths[i], true) } }
    }

    private suspend fun splitToMaxSize(
        srcPath: String,
        dir: File,
        displayName: String,
        maxSizeMb: Int
    ): Result<Pair<List<SplitOutput>, List<Int>>> {
        val maxBytes = maxSizeMb.toLong() * 1024L * 1024L
        val sizes = repository.measurePageSizes(srcPath, cacheDirProvider().absolutePath)
            .getOrElse { return Result.failure(it) }
        val plan = SplitPlanner.bySize(sizes, maxBytes)
        var parts = plan.parts
        var outputs: List<SplitOutput>
        var round = 0
        while (true) {
            outputs = exportParts(srcPath, dir, displayName, parts).getOrElse { return Result.failure(it) }
            val tooBig = outputs.indices.filter { i ->
                parts[i].count() > 1 && repository.fileSize(outputs[i].outputPath) > maxBytes
            }
            if (tooBig.isEmpty() || round >= MAX_SIZE_ROUNDS) break
            // Names embed the part total, so drop this round's files and re-export with the new split.
            outputs.forEach { repository.deleteFile(it.outputPath) }
            parts = parts.flatMapIndexed { i, r ->
                if (i in tooBig) {
                    val mid = r.first + (r.count() - 1) / 2
                    listOf(r.first..mid, (mid + 1)..r.last)
                } else listOf(r)
            }
            round++
        }
        val oversized = outputs.indices
            .filter { i -> parts[i].count() == 1 && repository.fileSize(outputs[i].outputPath) > maxBytes }
            .map { parts[it].first }
        return Result.success(outputs to (plan.oversizedPages + oversized).distinct().sorted())
    }

    fun splitDocument() {
        val state = _uiState.value
        val srcPath = state.splitSourcePath
        if (srcPath.isBlank() || state.splitOutputs.any { it.outputPath.isBlank() }) {
            _uiState.value = state.copy(splitResult = "Select a source document and set output paths")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSplitting = true, splitResult = "", splitMessage = null)
            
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
        private const val MAX_SIZE_ROUNDS = 3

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
