package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.R
import kotlin.coroutines.cancellation.CancellationException

/** One mapping from a failure to the message a tool screen shows. */
object ToolErrors {

    /** A [ToolUserException] keeps its own message; anything else is the generic one. */
    fun messageFor(t: Throwable): Int = (t as? ToolUserException)?.userMessageRes ?: R.string.tool_error_generic

    /** True when the message means the user has to (re-)enter the PDF's password. */
    fun isPasswordMessage(res: Int): Boolean =
        res == R.string.tool_enter_password || res == R.string.tool_error_wrong_password

    /**
     * Runs [block] and returns its failure instead of throwing, including running out of memory
     * on a large page. Cancellation is rethrown so leaving the screen still stops the work.
     */
    suspend fun <T> catching(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            Result.failure(e)
        }
}
