package com.pdfallrounder.app.devtools

/** What the regex screen gets back from a [RegexRunner]. */
sealed interface RegexResponse {
    /** The pattern ran. [run] may still be truncated or flagged as timed out. */
    data class Done(val run: RegexRun) : RegexResponse

    /** The input was refused: [ErrorKind.INVALID_REGEX] or [ErrorKind.TOO_LARGE]. */
    data class Rejected(val kind: ErrorKind) : RegexResponse

    /** The match did not finish in time and was stopped. */
    object TimedOut : RegexResponse

    /** The matcher could not be reached or died. The next request starts afresh. */
    object Failed : RegexResponse
}

/**
 * Runs a regex somewhere that can be killed if the pattern never finishes. On device that is
 * [RegexWorkerClient]; tests supply an in-process fake. A newer [run] cancels the wait of an older one.
 */
interface RegexRunner {
    suspend fun run(pattern: String, flags: Set<RegexFlag>, text: String): RegexResponse

    /** Releases any connection. The default does nothing. */
    fun close() {}
}
