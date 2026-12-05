package com.pdfallrounder.app.devtools

import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class RegexTesterTest {
    // JDK 9+ memoizes (a+)+$ so it no longer blows up on the JVM; this nested-wildcard pattern still does.
    private val SLOW = "(.*a){30}"

    @Test
    fun findsMatchesAndGroups() {
        val r = RegexTester.run("(\\w)(\\d)", emptySet(), "a1 b2")
        assertEquals(2, r.matches.size)
        assertEquals(0..1, r.matches[0].range)
        assertEquals(listOf("b", "2"), r.matches[1].groups)
    }

    @Test
    fun ignoreCaseFlag() {
        assertEquals(1, RegexTester.run("abc", setOf(RegexFlag.IGNORE_CASE), "ABC").matches.size)
    }

    @Test
    fun invalidPatternThrows() {
        val e = assertThrows(DevToolException::class.java) { RegexTester.run("(", emptySet(), "x") }
        assertEquals(ErrorKind.INVALID_REGEX, e.kind)
    }

    @Test
    fun capsAtMaxMatches() {
        val r = RegexTester.run("a", emptySet(), "a".repeat(1500))
        assertEquals(1000, r.matches.size)
        assertTrue(r.truncated)
    }

    @Test
    fun catastrophicPatternTimesOut() {
        val t0 = System.currentTimeMillis()
        val r = RegexTester.run(SLOW, emptySet(), "a".repeat(30) + "!", timeoutMs = 200)
        assertTrue(r.timedOut)
        assertTrue(System.currentTimeMillis() - t0 < 2000)
        RegexTester.awaitIdleForTest(5000)
    }

    @Test
    fun zeroLengthMatchesDoNotLoop() {
        assertEquals(3, RegexTester.run("x*", emptySet(), "ab").matches.size)
    }

    @Test
    fun textOverLimitThrows() {
        val e = assertThrows(DevToolException::class.java) {
            RegexTester.run("a", emptySet(), "a".repeat(RegexTester.MAX_REGEX_TEXT_CHARS + 1))
        }
        assertEquals(ErrorKind.TOO_LARGE, e.kind)
    }

    @Test
    fun busyWhileRunawayStillRunning() {
        // A frozen clock disables the charAt() deadline, so only the worker-thread wait can end the call.
        val now = AtomicLong(0)
        val bad = "a".repeat(30) + "!"
        val first = RegexTester.run(SLOW, emptySet(), bad, timeoutMs = 50, clock = { now.get() })
        assertTrue(first.timedOut)
        assertFalse(first.busy)

        val second = RegexTester.run("a", emptySet(), "a")
        assertTrue(second.busy)
        assertTrue(second.matches.isEmpty())

        // Advance the clock so the runaway worker's own deadline fires and it exits.
        now.set(Long.MAX_VALUE / 2)
        assertTrue(RegexTester.awaitIdleForTest(5000))
        val third = RegexTester.run("a", emptySet(), "a")
        assertFalse(third.busy)
        assertEquals(1, third.matches.size)
    }
}
