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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PDFEditorViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ── Document state ──

    @Test
    fun `pageCount is initially zero`() {
        val vm = PDFEditorViewModel()
        assertEquals(0, vm.pageCount.value)
    }

    @Test
    fun `currentPage starts at zero`() {
        val vm = PDFEditorViewModel()
        assertEquals(0, vm.currentPage.value)
    }

    @Test
    fun `pageBitmap is initially null`() {
        val vm = PDFEditorViewModel()
        assertNull(vm.pageBitmap.value)
    }

    @Test
    fun `isLoading is initially false`() {
        val vm = PDFEditorViewModel()
        assertFalse(vm.isLoading.value)
    }

    // ── Tool mode ──

    @Test
    fun `toolMode starts as NONE`() {
        val vm = PDFEditorViewModel()
        assertEquals(
            com.pdfallrounder.app.presentation.ui.editor.AnnotationOverlay.ToolMode.NONE,
            vm.toolMode.value
        )
    }

    @Test
    fun `setToolMode changes tool`() {
        val vm = PDFEditorViewModel()
        vm.setToolMode(com.pdfallrounder.app.presentation.ui.editor.AnnotationOverlay.ToolMode.DRAW)
        assertEquals(
            com.pdfallrounder.app.presentation.ui.editor.AnnotationOverlay.ToolMode.DRAW,
            vm.toolMode.value
        )
    }

    @Test
    fun `setToolMode to HIGHLIGHT`() {
        val vm = PDFEditorViewModel()
        vm.setToolMode(com.pdfallrounder.app.presentation.ui.editor.AnnotationOverlay.ToolMode.HIGHLIGHT)
        assertEquals(
            com.pdfallrounder.app.presentation.ui.editor.AnnotationOverlay.ToolMode.HIGHLIGHT,
            vm.toolMode.value
        )
    }

    // ── Stroke color and width ──

    @Test
    fun `strokeColor defaults to blue`() {
        val vm = PDFEditorViewModel()
        assertEquals(0xFF0000FF.toInt(), vm.strokeColor.value)
    }

    @Test
    fun `setStrokeColor changes color`() {
        val vm = PDFEditorViewModel()
        vm.setStrokeColor(0xFFFF0000.toInt())
        assertEquals(0xFFFF0000.toInt(), vm.strokeColor.value)
    }

    @Test
    fun `strokeWidth defaults to 4`() {
        val vm = PDFEditorViewModel()
        assertEquals(4f, vm.strokeWidth.value, 0.001f)
    }

    @Test
    fun `setStrokeWidth changes width`() {
        val vm = PDFEditorViewModel()
        vm.setStrokeWidth(8f)
        assertEquals(8f, vm.strokeWidth.value, 0.001f)
    }

    // ── Page navigation ──

    @Test
    fun `goToPage with negative does nothing before open`() = runTest(testDispatcher) {
        val vm = PDFEditorViewModel()
        vm.goToPage(-1)
        assertEquals(0, vm.currentPage.value)
    }

    @Test
    fun `goToPage with out of range does nothing before open`() = runTest(testDispatcher) {
        val vm = PDFEditorViewModel()
        vm.goToPage(100)
        assertEquals(0, vm.currentPage.value)
    }

    // ── Annotations ──

    @Test
    fun `currentPageAnnotations is initially empty`() {
        val vm = PDFEditorViewModel()
        assertTrue(vm.currentPageAnnotations.value.isEmpty())
    }

    @Test
    fun `undo on empty page does nothing`() {
        val vm = PDFEditorViewModel()
        vm.undo()
        assertTrue(vm.currentPageAnnotations.value.isEmpty())
    }

    @Test
    fun `clearPage removes annotations from current page`() {
        val vm = PDFEditorViewModel()
        vm.clearPage()
        assertTrue(vm.currentPageAnnotations.value.isEmpty())
    }

    // ── Password state ──

    @Test
    fun `needsPassword is initially false`() {
        val vm = PDFEditorViewModel()
        assertFalse(vm.needsPassword.value)
    }

    @Test
    fun `passwordError is initially null`() {
        val vm = PDFEditorViewModel()
        assertNull(vm.passwordError.value)
    }

    @Test
    fun `hasPassword is initially false`() {
        val vm = PDFEditorViewModel()
        assertFalse(vm.hasPassword.value)
    }

    @Test
    fun `cancelPassword resets password state`() {
        val vm = PDFEditorViewModel()
        vm.cancelPassword()
        assertFalse(vm.needsPassword.value)
        assertNull(vm.passwordError.value)
    }

    // ── Auto-save ──

    @Test
    fun `autoSaveRestoreAvailable is initially false`() {
        val vm = PDFEditorViewModel()
        assertFalse(vm.autoSaveRestoreAvailable.value)
    }

    @Test
    fun `dismissAutoSaveRestore resets state`() {
        val vm = PDFEditorViewModel()
        vm.dismissAutoSaveRestore()
        assertFalse(vm.autoSaveRestoreAvailable.value)
    }

    // ── Statistics ──

    @Test
    fun `statistics is initially null`() {
        val vm = PDFEditorViewModel()
        assertNull(vm.statistics.value)
    }

    @Test
    fun `DocStatistics default values`() {
        val stats = PDFEditorViewModel.DocStatistics()
        assertEquals(0, stats.totalPages)
        assertEquals(0, stats.totalChars)
        assertEquals(0, stats.totalWords)
        assertEquals(0, stats.totalSentences)
        assertTrue(stats.fonts.isEmpty())
        assertTrue(stats.pageSizes.isEmpty())
    }

    // ── Thumbnails ──

    @Test
    fun `thumbnails is initially empty`() {
        val vm = PDFEditorViewModel()
        assertTrue(vm.thumbnails.value.isEmpty())
    }
}
