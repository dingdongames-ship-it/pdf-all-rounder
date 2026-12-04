package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.PdfTool
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolContext
import com.pdfallrounder.app.data.tools.ToolResult
import com.pdfallrounder.app.data.tools.ToolUserException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ToolRunnerViewModelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val input get() = StagedInput(File("in.pdf"), "in.pdf", null)

    @Test
    fun successGoesRunningThenDone() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val outDir = tmp.newFolder()
        val vm = ToolRunnerViewModel(app, outDir, dispatcher)
        val seen = mutableListOf<ToolState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(seen) }
        val out = File(outDir, "a.pdf")

        vm.start(PdfTool<Unit> { _, _, ctx ->
            ctx.reportProgress(0.5f)
            ToolResult(listOf(out), 1)
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertTrue(seen.any { it is ToolState.Running && it.progress == 0.5f })
        assertEquals(ToolState.Done(ToolResult(listOf(out), 1)), seen.last())
        val firstRunning = seen.indexOfFirst { it is ToolState.Running && it.progress == 0.5f }
        assertTrue(firstRunning < seen.lastIndex)
    }

    @Test
    fun failingToolReportsErrorAndLeavesNoOutput() = runTest {
        val outDir = tmp.newFolder()
        val vm = ToolRunnerViewModel(app, outDir, StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, _ -> throw ToolUserException(R.string.tool_error_not_pdf) }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Failed(R.string.tool_error_not_pdf), vm.state.value)
        assertEquals(0, outDir.listFiles()!!.size)
    }

    @Test
    fun unexpectedExceptionMapsToGenericError() = runTest {
        val vm = ToolRunnerViewModel(app, tmp.newFolder(), StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, _ -> throw IllegalStateException("boom") }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Failed(R.string.tool_error_generic), vm.state.value)
    }

    @Test
    fun storageErrorMapsToStorageMessage() = runTest {
        val vm = ToolRunnerViewModel(app, tmp.newFolder(), StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, _ -> throw java.io.IOException("disk full") }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Failed(R.string.tool_error_storage), vm.state.value)
    }

    @Test
    fun cancelStopsBetweenPagesAndDeletesPartialOutput() = runTest {
        val vm = ToolRunnerViewModel(app, tmp.newFolder(), StandardTestDispatcher(testScheduler))
        var processed = 0
        var tempDir: File? = null

        vm.start(PdfTool<Unit> { _, _, ctx ->
            tempDir = ctx.tempDir
            File(ctx.tempDir, "partial.tmp").writeText("half")
            for (page in 1..10) {
                ctx.ensureActive()
                processed++
                if (page == 3) vm.cancel()
            }
            ToolResult(emptyList(), 10)
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Idle, vm.state.value)
        assertTrue("processed=$processed", processed < 5)
        assertFalse(tempDir!!.exists())
    }

    @Test
    fun onClearedCancelsRunningJob() = runTest {
        val store = ViewModelStore()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val outDir = tmp.newFolder()
        val vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ToolRunnerViewModel(app, outDir, dispatcher) as T
        })[ToolRunnerViewModel::class.java]
        var observedCancellation = false

        vm.start(PdfTool<Unit> { _, _, _ ->
            try {
                awaitCancellation()
            } catch (e: CancellationException) {
                observedCancellation = true
                throw e
            }
        }, input, Unit)
        testScheduler.runCurrent()
        store.clear()
        testScheduler.advanceUntilIdle()

        assertTrue(observedCancellation)
    }

    @Test
    fun onClearedStopsBlockingToolWithinOnePage() = runTest {
        val store = ViewModelStore()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val outDir = tmp.newFolder()
        val vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ToolRunnerViewModel(app, outDir, dispatcher) as T
        })[ToolRunnerViewModel::class.java]
        var processed = 0

        vm.start(PdfTool<Unit> { _, _, ctx ->
            for (page in 1..10) {
                ctx.ensureActive()
                processed++
                if (page == 3) store.clear()
            }
            ToolResult(emptyList(), 10)
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(3, processed)
    }

    private fun writeTwoOutputs(ctx: ToolContext) {
        for (n in 1..2) {
            ctx.writeOutput(File(ctx.outputDir, "out$n.pdf")) { it.writeText("x") }
        }
    }

    @Test
    fun cancelDeletesFinishedOutputsFromThisRun() = runTest {
        val outDir = tmp.newFolder()
        val keep = File(outDir, "existing.pdf").apply { writeText("keep") }
        lateinit var vm: ToolRunnerViewModel
        vm = ToolRunnerViewModel(app, outDir, StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, ctx ->
            writeTwoOutputs(ctx)
            vm.cancel()
            ctx.ensureActive()
            ToolResult(emptyList(), 2)
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Idle, vm.state.value)
        assertEquals(listOf(keep.name), outDir.list()!!.toList())
    }

    @Test
    fun failureDeletesFinishedOutputsFromThisRun() = runTest {
        val outDir = tmp.newFolder()
        val vm = ToolRunnerViewModel(app, outDir, StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, ctx ->
            writeTwoOutputs(ctx)
            throw IllegalStateException("boom")
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Failed(R.string.tool_error_generic), vm.state.value)
        assertEquals(0, outDir.listFiles()!!.size)
    }

    @Test
    fun unusableOutputDirFailsWithStorageError() = runTest {
        val blocker = tmp.newFile("blocker")
        val vm = ToolRunnerViewModel(app, File(blocker, "sub"), StandardTestDispatcher(testScheduler))
        var ran = false

        vm.start(PdfTool<Unit> { _, _, _ -> ran = true; ToolResult(emptyList(), 0) }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Failed(R.string.tool_error_storage), vm.state.value)
        assertFalse(ran)
    }

    @Test
    fun resetAfterDoneReturnsToIdleAndDeletesStagedInput() = runTest {
        val outDir = tmp.newFolder()
        val staged = tmp.newFile("staged.pdf").apply { writeText("pdf") }
        val vm = ToolRunnerViewModel(app, outDir, StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, _ -> ToolResult(emptyList(), 1) }, StagedInput(staged, "s.pdf", null), Unit)
        testScheduler.advanceUntilIdle()
        assertTrue(vm.state.value is ToolState.Done)

        vm.reset()
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Idle, vm.state.value)
        assertFalse(staged.exists())
    }

    @Test
    fun resetWhileRunningCancelsTheJob() = runTest {
        val vm = ToolRunnerViewModel(app, tmp.newFolder(), StandardTestDispatcher(testScheduler))
        var processed = 0

        vm.start(PdfTool<Unit> { _, _, ctx ->
            for (page in 1..10) {
                ctx.ensureActive()
                processed++
                if (page == 2) vm.reset()
            }
            ToolResult(emptyList(), 10)
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Idle, vm.state.value)
        assertEquals(2, processed)
    }

    @Test
    fun outOfMemoryMapsToGenericErrorInsteadOfCrashing() = runTest {
        val outDir = tmp.newFolder()
        val vm = ToolRunnerViewModel(app, outDir, StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, ctx ->
            writeTwoOutputs(ctx)
            throw OutOfMemoryError("page too large")
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Failed(R.string.tool_error_generic), vm.state.value)
        assertEquals(0, outDir.listFiles()!!.size)
    }

    @Test
    fun failureDeletesOnlyFilesThisRunWrote() = runTest {
        val outDir = tmp.newFolder()
        val vm = ToolRunnerViewModel(app, outDir, StandardTestDispatcher(testScheduler))

        vm.start(PdfTool<Unit> { _, _, ctx ->
            writeTwoOutputs(ctx)
            // Saved meanwhile by another tool or app into the same shared folder.
            File(ctx.outputDir, "someone else.pdf").writeText("keep")
            throw IllegalStateException("boom")
        }, input, Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(ToolState.Failed(R.string.tool_error_generic), vm.state.value)
        assertEquals(listOf("someone else.pdf"), outDir.list()!!.toList())
    }
}
