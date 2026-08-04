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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class PDFReaderViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ── Data classes ──

    @Test
    fun `ReflowLine stores text font size and paragraph break`() {
        val line = ReflowLine("Hello", 12f, isParagraphBreak = false)
        assertEquals("Hello", line.text)
        assertEquals(12f, line.fontSize, 0.001f)
        assertFalse(line.isParagraphBreak)
    }

    @Test
    fun `ReflowLine with paragraph break`() {
        val line = ReflowLine("", 0f, isParagraphBreak = true)
        assertTrue(line.isParagraphBreak)
        assertEquals("", line.text)
    }

    @Test
    fun `OutlineItem stores title pageIndex and depth`() {
        val item = OutlineItem("Chapter 1", 0, 0)
        assertEquals("Chapter 1", item.title)
        assertEquals(0, item.pageIndex)
        assertEquals(0, item.depth)
    }

    @Test
    fun `OutlineItem with nested depth`() {
        val item = OutlineItem("Subsection", 5, 2)
        assertEquals(5, item.pageIndex)
        assertEquals(2, item.depth)
    }

    @Test
    fun `Metadata stores all fields`() {
        val meta = Metadata("Title", "Author", "Subject", "Keywords")
        assertEquals("Title", meta.title)
        assertEquals("Author", meta.author)
        assertEquals("Subject", meta.subject)
        assertEquals("Keywords", meta.keywords)
    }

    @Test
    fun `Metadata with null fields`() {
        val meta = Metadata(null, null, null, null)
        assertNull(meta.title)
        assertNull(meta.author)
    }

    @Test
    fun `PageStats counts chars and words`() {
        val stats = PDFReaderViewModel.PageStats(charCount = 100, wordCount = 20)
        assertEquals(100, stats.charCount)
        assertEquals(20, stats.wordCount)
    }

    @Test
    fun `ExtractedImage stores metadata`() {
        val bitmap = android.graphics.Bitmap.createBitmap(50, 50, android.graphics.Bitmap.Config.ARGB_8888)
        val image = PDFReaderViewModel.ExtractedImage(
            bitmap = bitmap,
            width = 50,
            height = 50,
            positionLeft = 10f,
            positionTop = 20f,
            positionRight = 60f,
            positionBottom = 70f,
            pageIndex = 1
        )
        assertEquals(50, image.width)
        assertEquals(50, image.height)
        assertEquals(10f, image.positionLeft, 0.001f)
        assertEquals(1, image.pageIndex)
    }

    @Test
    fun `GlobalSearchMatch stores page charIndex charCount`() {
        val match = PDFReaderViewModel.GlobalSearchMatch(pageIndex = 2, charIndex = 10, charCount = 5)
        assertEquals(2, match.pageIndex)
        assertEquals(10, match.charIndex)
        assertEquals(5, match.charCount)
    }

    // ── Search logic ──

    @Test
    fun `clearSearch resets all search state`() = runTest(testDispatcher) {
        val vm = PDFReaderViewModel()
        // No document open — just verify search clear doesn't crash
        vm.clearSearch()
        // These remain default because no document is loaded
        assertEquals("", vm.searchQuery.value)
        assertEquals(-1, vm.currentSearchResult.value)
        assertTrue(vm.searchResults.value.isEmpty())
        assertTrue(vm.searchHighlightRects.value.isEmpty())
    }

    @Test
    fun `toggleSearch activates and deactivates`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.isSearchActive.value)
        vm.toggleSearch()
        assertTrue(vm.isSearchActive.value)
        vm.toggleSearch()
        assertFalse(vm.isSearchActive.value)
    }

    @Test
    fun `previousSearchResult does not go below zero`() {
        val vm = PDFReaderViewModel()
        vm.previousSearchResult()
        assertEquals(-1, vm.currentSearchResult.value)
    }

    @Test
    fun `nextSearchResult does not exceed results`() {
        val vm = PDFReaderViewModel()
        vm.nextSearchResult()
        assertEquals(-1, vm.currentSearchResult.value)
    }

    // ── Page navigation ──

    @Test
    fun `goToPage with negative index does nothing before open`() = runTest(testDispatcher) {
        val vm = PDFReaderViewModel()
        vm.goToPage(-1)
        assertEquals(0, vm.currentPage.value)
    }

    @Test
    fun `goToPage with zero does not crash`() = runTest(testDispatcher) {
        val vm = PDFReaderViewModel()
        vm.goToPage(0)
        assertEquals(0, vm.currentPage.value)
    }

    // ── Zoom ──

    @Test
    fun `setZoom clamps to valid range`() {
        val vm = PDFReaderViewModel()
        vm.setZoom(0.1f) // below min
        assertEquals(0.25f, vm.zoom.value, 0.001f)
        vm.setZoom(10f) // above max
        assertEquals(5.0f, vm.zoom.value, 0.001f)
        vm.setZoom(2.0f) // normal
        assertEquals(2.0f, vm.zoom.value, 0.001f)
    }

    // ── Form fields ──

    @Test
    fun `clearSelectedFormField resets selection`() {
        val vm = PDFReaderViewModel()
        assertNull(vm.selectedFormField.value)
        vm.clearSelectedFormField()
        assertNull(vm.selectedFormField.value)
    }

    @Test
    fun `hasFormFields is initially false`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.hasFormFields.value)
    }

    @Test
    fun `extractedImages is initially empty`() {
        val vm = PDFReaderViewModel()
        assertTrue(vm.extractedImages.value.isEmpty())
        assertFalse(vm.isExtracting.value)
    }

    @Test
    fun `clearExtractedImages resets images`() {
        val vm = PDFReaderViewModel()
        vm.clearExtractedImages()
        assertTrue(vm.extractedImages.value.isEmpty())
    }

    // ── Bookmarks ──

    @Test
    fun `isBookmarked is initially false`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.isBookmarked.value)
    }

    @Test
    fun `bookmarks is initially empty`() {
        val vm = PDFReaderViewModel()
        assertTrue(vm.bookmarks.value.isEmpty())
    }

    // ── TTS ──

    @Test
    fun `isSpeaking is initially false`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.isSpeaking.value)
    }

    @Test
    fun `speechSpeed defaults to 1`() {
        val vm = PDFReaderViewModel()
        assertEquals(1.0f, vm.speechSpeed.value, 0.001f)
    }

    @Test
    fun `setSpeechSpeed clamps rate`() {
        val vm = PDFReaderViewModel()
        vm.setSpeechSpeed(0.1f) // below min
        assertEquals(0.5f, vm.speechSpeed.value, 0.001f)
        vm.setSpeechSpeed(3.0f) // above max
        assertEquals(2.0f, vm.speechSpeed.value, 0.001f)
        vm.setSpeechSpeed(1.5f) // normal
        assertEquals(1.5f, vm.speechSpeed.value, 0.001f)
    }

    // ── Text reflow ──

    @Test
    fun `isReflowActive is initially false`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.isReflowActive.value)
        assertFalse(vm.isReflowing.value)
    }

    // ── Global search ──

    @Test
    fun `globalSearchQuery is initially empty`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.isGlobalSearchActive.value)
        assertEquals("", vm.globalSearchQuery.value)
        assertTrue(vm.globalSearchResults.value.isEmpty())
        assertFalse(vm.isGlobalSearching.value)
    }

    @Test
    fun `closeGlobalSearch resets state`() {
        val vm = PDFReaderViewModel()
        vm.closeGlobalSearch()
        assertFalse(vm.isGlobalSearchActive.value)
        assertEquals("", vm.globalSearchQuery.value)
        assertTrue(vm.globalSearchResults.value.isEmpty())
    }

    // ── Outline ──

    @Test
    fun `outline is initially empty`() {
        val vm = PDFReaderViewModel()
        assertTrue(vm.outline.value.isEmpty())
    }

    // ── Metadata ──

    @Test
    fun `metadata is initially null`() {
        val vm = PDFReaderViewModel()
        assertNull(vm.metadata.value)
    }

    // ── Page stats ──

    @Test
    fun `pageStats is initially null`() {
        val vm = PDFReaderViewModel()
        assertNull(vm.pageStats.value)
        assertNull(vm.totalStats.value)
    }

    // ── Error states ──

    @Test
    fun `error is initially null`() {
        val vm = PDFReaderViewModel()
        assertNull(vm.error.value)
    }

    @Test
    fun `isLoading is initially false`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.isLoading.value)
    }

    @Test
    fun `needsPassword is initially false`() {
        val vm = PDFReaderViewModel()
        assertFalse(vm.needsPassword.value)
        assertNull(vm.passwordError.value)
    }

    @Test
    fun `cancelPassword resets state`() {
        val vm = PDFReaderViewModel()
        vm.cancelPassword()
        assertFalse(vm.needsPassword.value)
        assertNull(vm.passwordError.value)
        // error is set to password message
        assertNotNull(vm.error.value)
    }

    @Test
    fun `getCurrentPageText returns empty initially`() {
        val vm = PDFReaderViewModel()
        assertEquals("", vm.getCurrentPageText())
    }
}
