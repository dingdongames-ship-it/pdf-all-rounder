package com.pdfallrounder.app.presentation.ui.tools

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
// Tall screen so the lazy grid composes every tile and the badge count is exact.
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolsScreenWave1Test {

    @get:Rule
    val composeRule = createComposeRule()

    /** Tiles live in a lazy grid, so scroll the grid until the tile is composed. */
    private fun scrollToTile(title: String) =
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(title))

    private fun setScreen(
        onOpenRedact: () -> Unit = {},
        onOpenFillForm: () -> Unit = {},
        onOpenAddImage: () -> Unit = {},
        onOpenDevTools: () -> Unit = {},
        nowMillis: Long = WAVE1_NEW_UNTIL - 1,
    ) {
        composeRule.setContent {
            ToolsScreen(
                onBack = {},
                onOpenScanner = {},
                onOpenMerge = {},
                onOpenSplit = {},
                onOpenAI = {},
                onOpenImageToPdf = {},
                onOpenTextToPdf = {},
                onOpenSignature = {},
                onOpenLock = {},
                onOpenUnlock = {},
                onOpenTrash = {},
                onUpgrade = {},
                onOpenRedact = onOpenRedact,
                onOpenFlatten = {},
                onOpenCrop = {},
                onOpenRemoveBlank = {},
                onOpenEditBookmarks = {},
                onOpenFillForm = onOpenFillForm,
                onOpenAddImage = onOpenAddImage,
                onOpenDevTools = onOpenDevTools,
                nowMillis = nowMillis,
            )
        }
    }

    @Test
    fun allSevenWave1ToolsArePresent() {
        setScreen()
        listOf(
            "Redact", "Flatten", "Crop pages", "Remove blank pages",
            "Edit bookmarks", "Fill form", "Add image",
        ).forEach { title ->
            scrollToTile(title)
            composeRule.onNodeWithText(title).assertIsDisplayed()
        }
    }

    @Test
    fun newBadgeShownOnNewTools() {
        setScreen()
        // One "New" badge per Wave 1 tool (7) plus the Developer tools tile (time is injected so the test never ages out).
        val count = composeRule.onAllNodesWithText("New", useUnmergedTree = true)
            .fetchSemanticsNodes().size
        assertEquals(8, count)
    }

    @Test
    fun devToolsTileShownAndClickable() {
        var calls = 0
        setScreen(onOpenDevTools = { calls++ })
        scrollToTile("Developer tools")
        composeRule.onNodeWithText("Developer").assertIsDisplayed()
        composeRule.onNodeWithText("Developer tools").assertIsDisplayed()
        composeRule.onNodeWithText("Developer tools").performClick()
        assertEquals(1, calls)
    }

    @Test
    fun devToolsBadgeHonoursOwnDate() {
        setScreen(nowMillis = WAVE1_NEW_UNTIL + 1)
        // Wave 1 badges have expired; the Developer tools tile keeps its own (open-ended) badge.
        val count = composeRule.onAllNodesWithText("New", useUnmergedTree = true)
            .fetchSemanticsNodes().size
        assertEquals(1, count)
    }

    @Test
    fun clickingRedactInvokesCallback() {
        var calls = 0
        setScreen(onOpenRedact = { calls++ })
        scrollToTile("Redact")
        composeRule.onNodeWithText("Redact").performClick()
        assertEquals(1, calls)
    }

    @Test
    fun clickingFillFormAndAddImageInvokeCallbacks() {
        var fill = 0
        var image = 0
        setScreen(onOpenFillForm = { fill++ }, onOpenAddImage = { image++ })
        scrollToTile("Fill form")
        composeRule.onNodeWithText("Fill form").performClick()
        scrollToTile("Add image")
        composeRule.onNodeWithText("Add image").performClick()
        assertEquals(1, fill)
        assertEquals(1, image)
    }
}
