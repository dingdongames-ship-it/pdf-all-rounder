package com.pdfallrounder.app.presentation.ui.reader

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pdfallrounder.app.domain.model.PDFDocument
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * UI smoke test for the library + file menu.
 *
 * Renders [ReaderScreen] directly with a single fake document and walks the
 * real interactions: the document card appears, the file menu opens with all
 * five actions (Open / Share / Rename / Details / Move to Trash), and Rename
 * opens the rename dialog.
 *
 * Runs under Robolectric in the JVM unit-test phase: Compose UI tests there are
 * fast and deterministic, whereas Espresso's idle-wait breaks on API 33+ and
 * preview emulators (InputManager.getInstance was removed).
 */
@RunWith(RobolectricTestRunner::class)
// Plain Application avoids PDFBridge's native lib load (not loadable on the JVM);
// ComponentActivity resolves from src/test/AndroidManifest.xml.
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderScreenSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val demoDoc = PDFDocument(path = "/tmp/demo.pdf", fileName = "demo.pdf")

    @Test
    fun libraryShowsDocumentAndFileMenuFlows() {
        composeRule.setContent {
            ReaderScreen(
                documents = listOf(demoDoc),
                isScanning = false,
                onOpenDocument = {},
                onRefresh = {},
                onSearchQuery = {}
            )
        }

        // The document card renders with its file name.
        composeRule.onNodeWithText("demo.pdf").assertIsDisplayed()

        // File menu opens with all five actions.
        composeRule.onNodeWithContentDescription("File menu").performClick()
        composeRule.onNodeWithText("Open").assertIsDisplayed()
        composeRule.onNodeWithText("Share").assertIsDisplayed()
        composeRule.onNodeWithText("Rename").assertIsDisplayed()
        composeRule.onNodeWithText("Details").assertIsDisplayed()
        composeRule.onNodeWithText("Move to Trash").assertIsDisplayed()

        // Rename opens the rename dialog; dismissing closes it cleanly.
        composeRule.onNodeWithText("Rename").performClick()
        composeRule.onNodeWithText("Rename file").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onAllNodesWithText("Rename file").assertCountEquals(0)
    }
}
