package com.pdfallrounder.app.devtools

import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

enum class RegexFlag { IGNORE_CASE, MULTILINE, DOT_ALL }

data class RegexMatch(val range: IntRange, val groups: List<String?>)

data class RegexRun(
    val matches: List<RegexMatch>,
    val truncated: Boolean,
    val timedOut: Boolean,
    val busy: Boolean = false,
)

object RegexTester {
    const val MAX_REGEX_TEXT_CHARS = 100_000
    private const val CLOCK_CHECK_INTERVAL = 1024
    private const val WAIT_SLACK_MS = 200L

    /** A worker that outlived its wait. While it is alive no new worker is started. */
    @Volatile
    private var abandoned: Thread? = null

    private class RegexTimeout : RuntimeException(null, null, false, false)

    /**
     * Wraps the input so a deadline can interrupt matching. On a JVM the matcher calls
     * charAt() so this fires; on Android the engine may copy the text natively, which is why
     * [run] also bounds the wait on a worker thread.
     */
    private class DeadlineText(
        private val inner: String,
        private val deadline: Long,
        private val clock: () -> Long,
    ) : CharSequence {
        private var calls = 0
        override val length: Int get() = inner.length
        override fun get(index: Int): Char {
            if (++calls % CLOCK_CHECK_INTERVAL == 0 && clock() > deadline) throw RegexTimeout()
            return inner[index]
        }
        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
            DeadlineText(inner.substring(startIndex, endIndex), deadline, clock)
        override fun toString(): String = inner
    }

    private class Job(
        val pattern: Pattern,
        val text: String,
        val maxMatches: Int,
        val timeoutMs: Long,
        val clock: () -> Long,
    ) : Runnable {
        val matches = ArrayList<RegexMatch>()
        var truncated = false
        var timedOut = false
        var error: Throwable? = null

        override fun run() {
            try {
                val m = pattern.matcher(DeadlineText(text, clock() + timeoutMs, clock))
                while (m.find()) {
                    if (matches.size >= maxMatches) {
                        synchronized(this) { truncated = true }
                        break
                    }
                    val groups = (1..m.groupCount()).map { m.group(it) }
                    val match = RegexMatch(m.start() until m.end(), groups)
                    synchronized(this) { matches.add(match) }
                }
            } catch (e: RegexTimeout) {
                synchronized(this) { timedOut = true }
            } catch (e: StackOverflowError) {
                synchronized(this) { timedOut = true }
            } catch (e: Throwable) {
                synchronized(this) { error = e }
            }
        }

        @Synchronized
        fun snapshot(forceTimedOut: Boolean): RegexRun =
            RegexRun(matches.toList(), truncated, timedOut || forceTimedOut)
    }

    @Synchronized
    fun run(
        pattern: String,
        flags: Set<RegexFlag>,
        text: String,
        maxMatches: Int = 1000,
        timeoutMs: Long = 2000,
        clock: () -> Long = System::currentTimeMillis,
    ): RegexRun {
        if (text.length > MAX_REGEX_TEXT_CHARS) {
            throw DevToolException(ErrorKind.TOO_LARGE, detail = "Text exceeds $MAX_REGEX_TEXT_CHARS characters")
        }
        var bits = 0
        if (RegexFlag.IGNORE_CASE in flags) bits = bits or Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        if (RegexFlag.MULTILINE in flags) bits = bits or Pattern.MULTILINE
        if (RegexFlag.DOT_ALL in flags) bits = bits or Pattern.DOTALL
        val compiled = try {
            Pattern.compile(pattern, bits)
        } catch (e: PatternSyntaxException) {
            throw DevToolException(ErrorKind.INVALID_REGEX, detail = e.description)
        }

        if (abandoned?.isAlive == true) return RegexRun(emptyList(), false, false, busy = true)
        abandoned = null

        val job = Job(compiled, text, maxMatches, timeoutMs, clock)
        val worker = Thread(job, "regex-tester").apply { isDaemon = true }
        worker.start()
        worker.join(timeoutMs + WAIT_SLACK_MS)
        if (worker.isAlive) {
            abandoned = worker
            return job.snapshot(forceTimedOut = true)
        }
        job.error?.let { throw it }
        return job.snapshot(forceTimedOut = false)
    }

    /** Test hook: waits until any abandoned worker has exited. Returns true if idle. */
    internal fun awaitIdleForTest(waitMs: Long): Boolean {
        val t = abandoned ?: return true
        t.join(waitMs)
        return !t.isAlive
    }
}
