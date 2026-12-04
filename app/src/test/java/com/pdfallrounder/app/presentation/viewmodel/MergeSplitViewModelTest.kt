package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import com.pdfallrounder.app.data.repository.PdfMergeSplitRepository
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MergeSplitViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @get:Rule
    val tmp = TemporaryFolder()

    private val mb = 1024L * 1024L

    private class FakeRepo(
        private val pageSizes: LongArray,
        private val realSizeFactor: Double = 1.0
    ) : PdfMergeSplitRepository {
        val splitCalls = mutableListOf<List<List<Int>>>()
        val splitPaths = mutableListOf<List<String>>()
        private val pathToPages = mutableMapOf<String, List<Int>>()

        override suspend fun mergeDocuments(sourcePaths: List<String>, outputPath: String) =
            Result.success(outputPath)

        override suspend fun splitDocument(
            sourcePath: String,
            pageRanges: List<IntArray>,
            outputPaths: List<String>
        ): Result<List<String>> {
            splitCalls.add(pageRanges.map { it.toList() })
            splitPaths.add(outputPaths)
            outputPaths.forEachIndexed { i, p -> pathToPages[p] = pageRanges[i].toList() }
            return Result.success(outputPaths)
        }

        override suspend fun getPageCount(path: String) = Result.success(pageSizes.size)
        override suspend fun measurePageSizes(sourcePath: String, tempDir: String) = Result.success(pageSizes)
        override suspend fun fileSize(path: String): Long =
            ((pathToPages[path] ?: emptyList()).sumOf { pageSizes[it] } * realSizeFactor).toLong()
        override suspend fun deleteFile(path: String) { pathToPages.remove(path) }
    }

    private fun vm(repo: PdfMergeSplitRepository) = MergeSplitViewModel(
        mockk<Application>(relaxed = true), repo, { tmp.root }, testDispatcher
    )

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

    @Test
    fun `EVERY_N_PAGES produces expected ranges and part names`() = runTest(testDispatcher) {
        val repo = FakeRepo(LongArray(7) { mb })
        val vm = vm(repo)
        vm.selectSplitSource("/docs/report.pdf")
        advanceUntilIdle()
        vm.setSplitMode(SplitMode.EVERY_N_PAGES)
        vm.setPagesPerPart(3)
        vm.splitByMode(tmp.root.absolutePath)
        advanceUntilIdle()

        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5), listOf(6)), repo.splitCalls.single())
        assertEquals(
            listOf("report (part 1 of 3).pdf", "report (part 2 of 3).pdf", "report (part 3 of 3).pdf"),
            repo.splitPaths.single().map { java.io.File(it).name }
        )
        assertTrue(vm.uiState.value.splitSucceeded)
        assertEquals(3, vm.uiState.value.splitOutputs.size)
        assertEquals(SplitMessage(com.pdfallrounder.app.R.string.split_done_files, listOf(3)), vm.uiState.value.splitMessage)
    }

    @Test
    fun `splitByMode without a source reports a resource message`() = runTest(testDispatcher) {
        val vm = vm(FakeRepo(LongArray(1)))
        vm.setSplitMode(SplitMode.EVERY_N_PAGES)
        vm.splitByMode(tmp.root.absolutePath)
        advanceUntilIdle()
        assertEquals(
            SplitMessage(com.pdfallrounder.app.R.string.split_select_source_first),
            vm.uiState.value.splitMessage
        )
    }

    @Test
    fun `MAX_SIZE keeps oversized page alone and reports it`() = runTest(testDispatcher) {
        val repo = FakeRepo(longArrayOf(2 * mb, 15 * mb, 2 * mb, 2 * mb, 2 * mb))
        val vm = vm(repo)
        vm.selectSplitSource("/docs/big.pdf")
        advanceUntilIdle()
        vm.setSplitMode(SplitMode.MAX_SIZE)
        vm.setMaxSizeMb(10)
        vm.splitByMode(tmp.root.absolutePath)
        advanceUntilIdle()

        assertEquals(listOf(listOf(0), listOf(1), listOf(2, 3, 4)), repo.splitCalls.last())
        assertEquals(listOf(1), vm.uiState.value.splitOversizedPages)
        assertTrue(vm.uiState.value.splitSucceeded)
        assertEquals("big (part 3 of 3).pdf", java.io.File(repo.splitPaths.last()[2]).name)
    }

    @Test
    fun `MAX_SIZE splits a part in half when its real size is over the limit`() = runTest(testDispatcher) {
        // Estimated 8 MB * 1.05 fits, but the real exported size is 1.3x, so the part must be halved.
        val repo = FakeRepo(longArrayOf(4 * mb, 4 * mb, 4 * mb), realSizeFactor = 1.3)
        val vm = vm(repo)
        vm.selectSplitSource("/docs/s.pdf")
        advanceUntilIdle()
        vm.setSplitMode(SplitMode.MAX_SIZE)
        vm.setMaxSizeMb(10)
        vm.splitByMode(tmp.root.absolutePath)
        advanceUntilIdle()

        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), repo.splitCalls.last())
        assertTrue(vm.uiState.value.splitOversizedPages.isEmpty())
        assertEquals("s (part 3 of 3).pdf", java.io.File(repo.splitPaths.last()[2]).name)
    }
}
