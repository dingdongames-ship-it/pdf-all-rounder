package com.pdfallrounder.app.data.tools

import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/** Thrown by [ToolContext.ensureActive] when the user cancelled the running tool. */
class ToolCancelledException : CancellationException("Tool cancelled")

/** An expected failure whose message is shown to the user as-is. */
class ToolUserException(val userMessageRes: Int) : Exception()

/** A PDF tool: reads [StagedInput], writes its outputs, reports progress. */
fun interface PdfTool<O> {
    suspend fun run(input: StagedInput, options: O, ctx: ToolContext): ToolResult
}

data class StagedInput(val file: File, val displayName: String, val password: String?)

/**
 * @param tempDir scratch space, deleted by the runner when the run ends.
 * @param ensureActive throws [ToolCancelledException] when cancelled; call between pages.
 * @param outputDir where finished files belong; write them with [writeOutput].
 * @param onOutputWritten told about every file [writeOutput] finished, so a failed or cancelled
 *   run can delete exactly what it wrote and nothing else in the shared folder.
 */
class ToolContext(
    val tempDir: File,
    val reportProgress: (Float) -> Unit,
    val ensureActive: () -> Unit,
    val outputDir: File,
    val onOutputWritten: (File) -> Unit = {},
) {
    /** Writes [target] with [ToolOutputWriter.writeAtomically] and records it as this run's output. */
    fun <T> writeOutput(target: File, write: (tmp: File) -> T): T {
        val result = ToolOutputWriter.writeAtomically(target, write)
        onOutputWritten(target)
        return result
    }
}

/** @param failedPages pages the tool could not process; the rest of the result is still good. */
data class ToolResult(
    val outputs: List<File>,
    val pageCount: Int,
    val summary: String? = null,
    val failedPages: Int = 0,
)
