package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SplitPlannerTest {
    private val mb = 1024L * 1024L

    @Test
    fun byPageCountEven() {
        assertEquals(listOf(0..4, 5..9), SplitPlanner.byPageCount(10, 5))
    }

    @Test
    fun byPageCountRemainder() {
        assertEquals(listOf(0..2, 3..5, 6..6), SplitPlanner.byPageCount(7, 3))
    }

    @Test
    fun byPageCountRejectsZero() {
        assertThrows(IllegalArgumentException::class.java) { SplitPlanner.byPageCount(10, 0) }
    }

    @Test
    fun bySizeGroupsUnderLimit() {
        val plan = SplitPlanner.bySize(longArrayOf(4 * mb, 4 * mb, 4 * mb, 4 * mb), 10 * mb)
        assertEquals(listOf(0..1, 2..3), plan.parts)
        assertTrue(plan.oversizedPages.isEmpty())
    }

    @Test
    fun bySizeOversizedPageAlone() {
        val plan = SplitPlanner.bySize(longArrayOf(2 * mb, 15 * mb, 2 * mb), 10 * mb)
        assertEquals(listOf(0..0, 1..1, 2..2), plan.parts)
        assertEquals(listOf(1), plan.oversizedPages)
    }

    @Test
    fun bySizeCoversEveryPageOnce() {
        val rnd = Random(42)
        val sizes = LongArray(60) { rnd.nextLong(1, 20) * mb / 2 }
        val plan = SplitPlanner.bySize(sizes, 10 * mb)
        val all = plan.parts.flatMap { it.toList() }
        assertEquals((0 until 60).toList(), all)
    }
}
