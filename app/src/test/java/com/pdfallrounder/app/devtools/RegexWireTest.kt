package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RegexWireTest {
    @Test
    fun requestRoundTrips() {
        val flags = setOf(RegexFlag.IGNORE_CASE, RegexFlag.DOT_ALL)
        val r = RegexWire.readRequest(RegexWire.request(7, "a(b)", flags, "text"))
        assertNotNull(r)
        assertEquals(7, r!!.id)
        assertEquals("a(b)", r.pattern)
        assertEquals(flags, r.flags)
        assertEquals("text", r.text)
    }

    @Test
    fun successRoundTripsMatchesGroupsAndFlags() {
        val run = RegexRun(
            listOf(RegexMatch(0 until 2, listOf("a", null)), RegexMatch(3 until 3, emptyList())),
            truncated = true, timedOut = false,
        )
        val back = RegexWire.readResponse(RegexWire.success(1, run)) as RegexResponse.Done
        assertEquals(run, back.run)
    }

    @Test
    fun longGroupsAreShortenedAndHugePayloadsMarkedTruncated() {
        val long = "x".repeat(5_000)
        val one = RegexWire.readResponse(
            RegexWire.success(1, RegexRun(listOf(RegexMatch(0 until 1, listOf(long))), false, false)),
        ) as RegexResponse.Done
        assertEquals(RegexWire.MAX_GROUP_CHARS, one.run.matches[0].groups[0]!!.length)

        val many = RegexRun(List(1000) { RegexMatch(it until it + 1, List(5) { long }) }, false, false)
        val back = RegexWire.readResponse(RegexWire.success(1, many)) as RegexResponse.Done
        assertTrue(back.run.truncated)
        assertTrue(back.run.matches.size < 1000)
        assertTrue(back.run.matches.sumOf { m -> m.groups.sumOf { it?.length ?: 0 } } <= RegexWire.MAX_PAYLOAD_CHARS)
    }

    @Test
    fun rejectedAndErrorReplies() {
        assertEquals(
            RegexResponse.Rejected(ErrorKind.INVALID_REGEX),
            RegexWire.readResponse(RegexWire.rejected(1, ErrorKind.INVALID_REGEX)),
        )
        assertEquals(RegexResponse.Failed, RegexWire.readResponse(RegexWire.error(1)))
        assertEquals(RegexResponse.Failed, RegexWire.readResponse(android.os.Bundle()))
    }
}
