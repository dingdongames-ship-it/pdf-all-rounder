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

    /** Bumped by [start] and [reset]; a run only publishes state while its own generation is current. */
    @Volatile private var generation = 0

    /** The staged copy the last run read, deleted by [reset]. */
    private var lastInput: File? = null

    fun <O> start(tool: PdfTool<O>, input: StagedInput, options: O) {
        if (job?.isActive == true) return
        cancelRequested = false
        val gen = ++generation
        lastInput = input.file
        _state.value = ToolState.Running(0f, null)
        job = scope.launch { execute(gen, tool, input, options) }
    }

    fun cancel() {
        cancelRequested = true
        job?.cancel()
    }

    /**
     * Back to [ToolState.Idle] for the next use of the tool screen: cancels any active job and
     * deletes the staged input it was given. Tool screens share one Activity, so without this a
     * finished result would still be showing the next time the tool is opened.
     */
    fun reset() {
        cancel()
        generation++
        _state.value = ToolState.Idle
        val staged = lastInput
        lastInput = null
        if (staged != null) scope.launch { staged.delete() }
    }

    private suspend fun <O> execute(gen: Int, tool: PdfTool<O>, input: StagedInput, options: O) {
        // A run that was reset away must not overwrite the state of whatever came after it.
        fun publish(s: ToolState) {
            if (gen == generation) _state.value = s
        }
        val tempDir = File(getApplication<Application>().cacheDir, "tool-tmp/${UUID.randomUUID()}")
        val runJob = currentCoroutineContext()[Job]
        // Only what this run wrote: the output folder is shared with other tools and apps.
        val written = java.util.Collections.synchronizedList(ArrayList<File>())
        var succeeded = false
        try {
            tempDir.mkdirs()
            if (!outputDir.isDirectory && !outputDir.mkdirs() && !outputDir.isDirectory) {
                throw IOException("Cannot create output directory")
            }
            val ctx = ToolContext(
                tempDir = tempDir,
                reportProgress = { p -> publish(ToolState.Running(p, null)) },
                ensureActive = {
                    if (cancelRequested || runJob?.isActive == false) throw ToolCancelledException()
                },
                outputDir = outputDir,
                onOutputWritten = { written.add(it) },
            )
            publish(ToolState.Done(tool.run(input, options, ctx)))
            succeeded = true
        } catch (e: ToolCancelledException) {
            publish(ToolState.Idle)
        } catch (e: CancellationException) {
            publish(ToolState.Idle)
            throw e
        } catch (e: ToolUserException) {
            publish(ToolState.Failed(e.userMessageRes))
        } catch (e: IOException) {
            publish(ToolState.Failed(R.string.tool_error_storage))
        } catch (e: Exception) {
            publish(ToolState.Failed(R.string.tool_error_generic))
        } catch (e: OutOfMemoryError) {
            // A huge page or image must not take the app down; the user gets the generic error.
            publish(ToolState.Failed(R.string.tool_error_generic))
        } finally {
            tempDir.deleteRecursively()
            if (!succeeded) {
                // A cancelled or failed run leaves none of its own files behind.
                synchronized(written) { written.toList() }.forEach { it.delete() }
            }
        }
    }

    override fun onCleared() {
        cancelRequested = true
        scope.cancel()
        ToolInputStager(getApplication()).clear()
    }
}
