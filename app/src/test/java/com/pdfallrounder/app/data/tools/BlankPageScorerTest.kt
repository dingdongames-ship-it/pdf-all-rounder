package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankPageScorerTest {

    @Test
    fun allWhiteIsZero() {
        val white = IntArray(100) { 0xFFFFFFFF.toInt() }
        assertEquals(0f, BlankPageScorer.darkPixelRatio(white), 0f)
    }

    @Test
    fun ratioCountsDarkPixels() {
        val px = IntArray(100) { if (it < 3) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        assertEquals(0.03f, BlankPageScorer.darkPixelRatio(px), 1e-6f)
    }

    @Test
    fun textMakesPageNotBlank() {
        assertFalse(BlankPageScorer.isBlank(5, 0f, 0.5f))
    }

    @Test
    fun scanNoiseUnderLimitIsBlank() {
        assertTrue(BlankPageScorer.isBlank(0, 0.002f, 0.5f))
    }

    @Test
    fun contentOverLimitIsNotBlank() {
        assertFalse(BlankPageScorer.isBlank(0, 0.05f, 1f))
    }

    @Test
    fun sensitivityEndpoints() {
        assertEquals(0.001f, BlankPageScorer.ratioForSensitivity(0f), 1e-6f)
        assertEquals(0.02f, BlankPageScorer.ratioForSensitivity(1f), 1e-6f)
    }
}
