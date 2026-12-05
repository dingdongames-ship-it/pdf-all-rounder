package com.pdfallrounder.app.presentation.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

class PageManagerViewModelTest {

    private fun pages(vararg indices: Int) = indices.map { PageItem(index = it) }

    @Test
    fun deletedPagesAreRemovedAndLaterPagesShiftDown() {
        val result = PageManagerViewModel.remapAfterDelete(pages(0, 1, 2, 3, 4), setOf(1, 3))
        assertEquals(listOf(0, 1, 2), result.map { it.index })
    }

    @Test
    fun onScreenOrderIsKeptAfterReorderThenDelete() {
        // The user moved page 4 to the front, then deleted page 1.
        val result = PageManagerViewModel.remapAfterDelete(pages(4, 0, 1, 2, 3), setOf(1))
        // Old 4 -> 3, old 0 -> 0, old 2 -> 1, old 3 -> 2; order on screen unchanged.
        assertEquals(listOf(3, 0, 1, 2), result.map { it.index })
    }

    @Test
    fun rotationSurvivesTheRemap() {
        val items = listOf(PageItem(index = 0), PageItem(index = 2, rotation = 90))
        val result = PageManagerViewModel.remapAfterDelete(items + PageItem(index = 1), setOf(1))
        assertEquals(PageItem(index = 1, rotation = 90), result[1])
    }
}
