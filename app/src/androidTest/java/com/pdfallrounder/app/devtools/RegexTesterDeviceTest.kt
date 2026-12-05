package com.pdfallrounder.app.devtools

import android.util.Log
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies the regex timeout on a real Android runtime, where the engine may bypass charAt(). */
class RegexTesterDeviceTest {
    @Test
    fun catastrophicPatternTimesOutOnDevice() {
        val t0 = System.nanoTime()
        val r = RegexTester.run("(a+)+$", emptySet(), "a".repeat(30) + "!")
        val ms = (System.nanoTime() - t0) / 1_000_000
        // Default timeoutMs is 2000: ~2000 ms means the charAt() deadline fired; ~2200 ms means the thread wait did.
        Log.i("RegexDeviceTest", "timedOut=${r.timedOut} busy=${r.busy} elapsedMs=$ms")
        assertTrue("expected timedOut, took ${ms}ms", r.timedOut)
        assertTrue("took ${ms}ms", ms < 3000)
    }
}
