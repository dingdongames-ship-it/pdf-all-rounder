package com.pdfallrounder.app.presentation.viewmodel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MergeSplitViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `PageRange label for single page`() {
        val range = PageRange(0, 0)
        assertEquals("Page 1", range.label)
    }

    @Test
    fun `PageRange label for range`() {
        val range = PageRange(2, 4)
        assertEquals("Pages 3-5", range.label)
    }

    @Test
    fun `PageRange label for multi-page range`() {
        val range = PageRange(0, 9)
        assertEquals("Pages 1-10", range.label)
    }

    @Test
    fun `MergeSplitUiState default values`() {
        val state = MergeSplitUiState()
        assertEquals(MergeSplitTab.MERGE, state.activeTab)
        assertTrue(state.selectedDocPaths.isEmpty())
        assertFalse(state.isMerging)
        assertFalse(state.isSplitting)
        assertEquals("", state.splitSourcePath)
        assertEquals(0, state.splitSourcePageCount)
    }

    @Test
    fun `SplitOutput label delegates to PageRange`() {
        val output = SplitOutput(range = PageRange(0, 2), outputPath = "/out/test.pdf")
        assertEquals("Pages 1-3", output.range.label)
        assertEquals("/out/test.pdf", output.outputPath)
        assertFalse(output.isComplete)
    }

    @Test
    fun `MergeSplitTab enum values`() {
        assertEquals(2, MergeSplitTab.entries.size)
        assertEquals(MergeSplitTab.MERGE, MergeSplitTab.valueOf("MERGE"))
        assertEquals(MergeSplitTab.SPLIT, MergeSplitTab.valueOf("SPLIT"))
    }
}
