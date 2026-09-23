package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests for [PDFScannerViewModel].
 *
 * Uses [RobolectricTestRunner] to provide real Android SDK class implementations
 * (e.g., [Bitmap.createBitmap]) that would otherwise throw "Stub!" on JVM.
 *
 * ⚠️ All [capturePage] calls are followed by [advanceUntilIdle] because
 * `capturePage` launches a coroutine via [androidx.lifecycle.viewModelScope]
 * which dispatches on the [TestDispatcher] — without advancing, the coroutine
 * body never executes before the next assertion.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class PDFScannerViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: PDFScannerViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // Inject the test dispatcher as the IO dispatcher so capturePage/setFilter
        // run deterministically on the scheduler (Dispatchers.IO is a real pool the
        // test scheduler cannot advance).
        viewModel = PDFScannerViewModel(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun advance() {
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @Test
    fun `initial state is empty`() {
        assertTrue(viewModel.capturedPages.value.isEmpty())
        assertEquals("", viewModel.latestOcrText.value)
        assertEquals("", viewModel.statusMessage.value)
        assertFalse(viewModel.isCapturing.value)
    }

    @Test
    fun `capturePage adds bitmap to list`() = runTest(testDispatcher) {
        val bitmap = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888)
        viewModel.capturePage(bitmap, "")
        advance()

        assertEquals(1, viewModel.capturedPages.value.size)
        assertEquals("Page 1 captured", viewModel.statusMessage.value)
    }

    @Test
    fun `capturePage adds multiple pages sequentially`() = runTest(testDispatcher) {
        val b1 = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val b2 = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        viewModel.capturePage(b1, "")
        advance()
        viewModel.capturePage(b2, "")
        advance()

        assertEquals(2, viewModel.capturedPages.value.size)
        assertEquals("Page 2 captured", viewModel.statusMessage.value)
    }

    @Test
    fun `removePage removes correct index`() = runTest(testDispatcher) {
        val b1 = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val b2 = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        viewModel.capturePage(b1, "")
        advance()
        viewModel.capturePage(b2, "")
        advance()

        viewModel.removePage(0)
        assertEquals(1, viewModel.capturedPages.value.size)
        assertEquals(b2, viewModel.capturedPages.value[0])
    }

    @Test
    fun `removePage does nothing for invalid index`() = runTest(testDispatcher) {
        viewModel.capturePage(Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888), "")
        advance()
        viewModel.removePage(5) // out of bounds
        assertEquals(1, viewModel.capturedPages.value.size)
    }

    @Test
    fun `movePageToFront reorders pages`() = runTest(testDispatcher) {
        val b1 = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val b2 = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        viewModel.capturePage(b1, "")
        advance()
        viewModel.capturePage(b2, "")
        advance()

        viewModel.movePageToFront(1)
        assertEquals(b2, viewModel.capturedPages.value[0])
        assertEquals(b1, viewModel.capturedPages.value[1])
    }

    @Test
    fun `movePageToFront does nothing for index 0`() = runTest(testDispatcher) {
        val b1 = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val b2 = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        viewModel.capturePage(b1, "")
        advance()
        viewModel.capturePage(b2, "")
        advance()

        viewModel.movePageToFront(0)
        assertEquals(2, viewModel.capturedPages.value.size)
        assertEquals(b1, viewModel.capturedPages.value[0])
    }

    @Test
    fun `clearPages removes all pages`() = runTest(testDispatcher) {
        viewModel.capturePage(Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888), "")
        advance()
        viewModel.capturePage(Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888), "")
        advance()

        viewModel.clearPages()
        assertTrue(viewModel.capturedPages.value.isEmpty())
        assertEquals("", viewModel.statusMessage.value)
    }
}
