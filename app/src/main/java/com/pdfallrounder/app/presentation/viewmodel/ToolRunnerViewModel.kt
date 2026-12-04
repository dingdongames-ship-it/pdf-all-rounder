package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.PdfTool
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolCancelledException
import com.pdfallrounder.app.data.tools.ToolContext
import com.pdfallrounder.app.data.tools.ToolInputStager
import com.pdfallrounder.app.data.tools.ToolResult
import com.pdfallrounder.app.data.tools.ToolUserException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

sealed interface ToolState {
    data object Idle : ToolState
    data class Running(val progress: Float, val message: String?) : ToolState
    data class Done(val result: ToolResult) : ToolState
    data class Failed(val messageRes: Int) : ToolState
}

open class ToolRunnerViewModel(
    app: Application,
    private val outputDir: File,
    dispatcher: CoroutineDispatcher,
) : AndroidViewModel(app) {

    constructor(app: Application) : this(
        app,
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            "PDF All Rounder",
        ),
        Dispatchers.IO,
    )

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _state = MutableStateFlow<ToolState>(ToolState.Idle)
    val state: StateFlow<ToolState> = _state

    private var job: Job? = null
    @Volatile private var cancelRequested = false

    fun <O> start(tool: PdfTool<O>, input: StagedInput, options: O) {
        if (job?.isActive == true) return
        cancelRequested = false
        _state.value = ToolState.Running(0f, null)
        job = scope.launch { execute(tool, input, options) }
    }

    fun cancel() {
        cancelRequested = true
        job?.cancel()
    }

    private suspend fun <O> execute(tool: PdfTool<O>, input: StagedInput, options: O) {
        val tempDir = File(getApplication<Application>().cacheDir, "tool-tmp/${UUID.randomUUID()}")
        val runJob = currentCoroutineContext()[Job]
        var existingOutputs: Set<String> = emptySet()
        var succeeded = false
        try {
            tempDir.mkdirs()
            if (!outputDir.isDirectory && !outputDir.mkdirs() && !outputDir.isDirectory) {
                throw IOException("Cannot create output directory")
            }
            existingOutputs = outputDir.list()?.toSet().orEmpty()
            val ctx = ToolContext(
                tempDir = tempDir,
                reportProgress = { p -> _state.value = ToolState.Running(p, null) },
                ensureActive = {
                    if (cancelRequested || runJob?.isActive == false) throw ToolCancelledException()
                },
                outputDir = outputDir,
            )
            _state.value = ToolState.Done(tool.run(input, options, ctx))
            succeeded = true
        } catch (e: ToolCancelledException) {
            _state.value = ToolState.Idle
        } catch (e: CancellationException) {
            _state.value = ToolState.Idle
            throw e
        } catch (e: ToolUserException) {
            _state.value = ToolState.Failed(e.userMessageRes)
        } catch (e: IOException) {
            _state.value = ToolState.Failed(R.string.tool_error_storage)
        } catch (e: Exception) {
            _state.value = ToolState.Failed(R.string.tool_error_generic)
        } finally {
            tempDir.deleteRecursively()
            if (!succeeded) {
                // A cancelled or failed run leaves nothing behind in the output folder.
                outputDir.listFiles()?.filter { it.name !in existingOutputs }?.forEach { it.delete() }
            }
        }
    }

    override fun onCleared() {
        cancelRequested = true
        scope.cancel()
        ToolInputStager(getApplication()).clear()
    }
}
