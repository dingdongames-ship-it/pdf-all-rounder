package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedactPlanTest {

    private val b = ViewBox(0.1f, 0.1f, 0.5f, 0.5f)

    @Test fun onlyPagesWithBoxes() {
        val options = RedactOptions(mapOf(0 to emptyList(), 2 to listOf(b), 1 to listOf(b)))
        assertEquals(listOf(1, 2), RedactPlan.pagesToRasterise(options))
    }

    @Test fun zeroAreaBoxesAreIgnored() {
        val flat = ViewBox(0.2f, 0.3f, 0.6f, 0.3f)
        val thin = ViewBox(0.4f, 0.1f, 0.4f, 0.9f)
        val offPage = ViewBox(1.2f, 0.1f, 1.5f, 0.5f)
        val options = RedactOptions(mapOf(0 to listOf(flat, thin, offPage), 3 to listOf(flat, b)))
        assertEquals(listOf(3), RedactPlan.pagesToRasterise(options))
        assertEquals(listOf(b), RedactPlan.boxesFor(options, 3))
        assertEquals(emptyList<ViewBox>(), RedactPlan.boxesFor(options, 0))
        assertEquals(1, RedactPlan.boxCount(options))
    }

    @Test fun boxesAreClampedAndNormalised() {
        assertEquals(ViewBox(0f, 0.2f, 0.5f, 1f), RedactPlan.clamp(ViewBox(0.5f, 1.4f, -0.3f, 0.2f)))
        assertNull(RedactPlan.clamp(ViewBox(-0.5f, 0f, -0.1f, 1f)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonFiniteBoxIsRejectedNotSkipped() {
        RedactPlan.clamp(ViewBox(Float.NaN, 0f, 0.5f, 0.5f))
    }

    @Test fun negativePageIndicesAreDropped() {
        val options = RedactOptions(mapOf(-1 to listOf(b), 4 to listOf(b)))
        assertEquals(listOf(4), RedactPlan.pagesToRasterise(options))
    }
}
