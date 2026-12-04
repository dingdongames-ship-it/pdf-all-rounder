package com.pdfallrounder.app.presentation.ui.tools

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.pdfallrounder.app.data.tools.PdfTool
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolResult
import com.pdfallrounder.app.presentation.viewmodel.ToolRunnerViewModel
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolScreenFlowTest {

    @get:Rule val composeRule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    /** A runner whose last job already finished, as after using a tool and leaving its screen. */
    private fun finishedRunner(): Pair<ToolRunnerViewModel, File> {
        val vm = ToolRunnerViewModel(app, tmp.newFolder(), Dispatchers.Unconfined)
        val out = tmp.newFile("old (flattened).pdf")
        vm.start(PdfTool<Unit> { _, _, _ -> ToolResult(listOf(out), 1) }, StagedInput(tmp.newFile("in.pdf"), "in.pdf", null), Unit)
        assertEquals(ToolState.Done(ToolResult(listOf(out), 1)), vm.state.value)
        return vm to out
    }

    @Test
    fun reenteringAToolAfterAFinishedJobShowsChoosePdf() {
        val (vm, _) = finishedRunner()

        composeRule.setContent { FlattenScreen(onBack = {}, onFinished = {}, onOpenResult = {}, viewModel = vm) }

        composeRule.onNodeWithText("Choose PDF").assertIsDisplayed()
        composeRule.onNodeWithText("old (flattened).pdf").assertDoesNotExist()
        assertEquals(ToolState.Idle, vm.state.value)
    }

    @Test
    fun openOnTheResultOpensTheOutputFile() {
        val vm = ToolRunnerViewModel(app, tmp.newFolder(), Dispatchers.Unconfined)
        val out = tmp.newFile("doc (flattened).pdf")
        val opened = mutableListOf<File>()
        composeRule.setContent {
            FlattenScreen(onBack = {}, onFinished = {}, onOpenResult = { opened += it }, viewModel = vm)
        }

        composeRule.runOnIdle {
            vm.start(PdfTool<Unit> { _, _, _ -> ToolResult(listOf(out), 1) }, StagedInput(tmp.newFile("in.pdf"), "in.pdf", null), Unit)
        }
        composeRule.onNodeWithText("Open").performClick()

        assertEquals(listOf(out), opened)
    }
}
