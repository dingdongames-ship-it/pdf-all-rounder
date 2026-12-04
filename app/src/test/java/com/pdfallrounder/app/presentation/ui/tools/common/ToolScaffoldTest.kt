package com.pdfallrounder.app.presentation.ui.tools.common

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolResult
import com.pdfallrounder.app.presentation.viewmodel.ToolState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolScaffoldTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: ToolState,
        picked: StagedInput? = null,
        onCancel: () -> Unit = {},
    ) {
        composeRule.setContent {
            ToolScaffold(
                title = "Test tool",
                state = state,
                onBack = {},
                onPickedFile = { _, _ -> },
                onCancel = onCancel,
                onOpenResult = {},
                onDone = {},
                picked = picked,
                needsPassword = false,
                onPasswordEntered = {},
            ) { }
        }
    }

    @Test
    fun runningShowsProgressAndCancel() {
        var cancelled = 0
        show(ToolState.Running(0.4f, "Page 2 of 5"), onCancel = { cancelled++ })
        composeRule.onNodeWithText("Page 2 of 5").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun doneShowsOpenAndShare() {
        show(ToolState.Done(ToolResult(listOf(File("x (redacted).pdf")), 3)))
        composeRule.onNodeWithText("x (redacted).pdf").assertIsDisplayed()
        composeRule.onNodeWithText("Open").assertIsDisplayed()
        composeRule.onNodeWithText("Share").assertIsDisplayed()
    }

    @Test
    fun failedShowsMessage() {
        show(ToolState.Failed(R.string.tool_error_generic))
        val text = ApplicationProvider.getApplicationContext<android.app.Application>()
            .getString(R.string.tool_error_generic)
        composeRule.onNodeWithText(text).assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun idleWithoutFileShowsChoosePdf() {
        show(ToolState.Idle, picked = null)
        composeRule.onNodeWithText("Choose PDF").assertIsDisplayed()
    }
}
