package com.pdfallrounder.app.devtools

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class TimestampsTest {
    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun formatUtc() {
        assertEquals("1970-01-01 00:00:00 UTC", Timestamps.format(0, utc))
        assertEquals("2027-01-04 00:00:00 UTC", Timestamps.format(1_799_020_800_000L, utc))
    }

    @Test
    fun formatKolkata() {
        assertTrue(Timestamps.format(0, TimeZone.getTimeZone("Asia/Kolkata")).startsWith("1970-01-01 05:30:00"))
    }

    @Test
    fun parseValid() {
        assertEquals(1_799_020_800_000L, Timestamps.parse("2027-01-04 00:00:00", utc))
    }

    @Test
    fun parseInvalidThrows() {
        val e = assertThrows(DevToolException::class.java) { Timestamps.parse("2027-13-40 00:00:00", utc) }
        assertEquals(ErrorKind.INVALID_DATE, e.kind)
        assertThrows(DevToolException::class.java) { Timestamps.parse("2027-01-04", utc) }
    }

    @Test
    fun detectUnit() {
        assertEquals(EpochUnit.SECONDS, Timestamps.detectUnit(1_799_020_800))
        assertEquals(EpochUnit.MILLIS, Timestamps.detectUnit(1_799_020_800_000))
    }
}
