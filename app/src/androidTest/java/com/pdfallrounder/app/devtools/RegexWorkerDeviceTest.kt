package com.pdfallrounder.app.devtools

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Binds the real [RegexWorkerService] in its own process. The catastrophic pattern must be stopped by
 * killing the worker, and the next request must rebind and succeed.
 */
class RegexWorkerDeviceTest {
    private lateinit var client: RegexWorkerClient

    @Before
    fun setUp() {
        client = RegexWorkerClient(InstrumentationRegistry.getInstrumentation().targetContext)
    }

    @After
    fun tearDown() {
        client.close()
    }

    private fun run(pattern: String, text: String): RegexResponse =
        runBlocking { client.run(pattern, emptySet(), text) }

    @Test
    fun catastrophicPatternTimesOutThenWorkerRebinds() {
        // Warm-up: process start and bind are not part of the timeout budget.
        val warm = run("a", "aa")
        assertTrue("warm-up should match, got $warm", warm is RegexResponse.Done)

        val t0 = System.nanoTime()
        val evil = run("(a+)+$", "a".repeat(5000) + "!")
        val ms = (System.nanoTime() - t0) / 1_000_000
        Log.i("RegexWorkerDeviceTest", "evil=$evil elapsedMs=$ms")
        assertTrue("expected TimedOut, got $evil", evil === RegexResponse.TimedOut)
        assertTrue("took ${ms}ms", ms < 3_000)

        val after = run("a", "aa")
        assertTrue("expected Done after rebind, got $after", after is RegexResponse.Done)
        assertEquals(2, (after as RegexResponse.Done).run.matches.size)
    }

    @Test
    fun invalidPatternIsRejected() {
        assertEquals(RegexResponse.Rejected(ErrorKind.INVALID_REGEX), run("(", "abc"))
    }
}
