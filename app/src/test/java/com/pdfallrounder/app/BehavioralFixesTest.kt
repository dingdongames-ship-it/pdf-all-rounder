package com.pdfallrounder.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pdfallrounder.app.features.TranslationFeatureLauncher
import com.pdfallrounder.app.presentation.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Behavioral tests for the four fixes:
 *  1. System back navigation returns to the previous screen instead of exiting.
 *  2. "Split PDF" opens the Merge/Split screen on the Split tab.
 *  3. Tools top-bar icons expose accessibility labels.
 *  4. The translation launcher's fast-path gate detects loadable module classes.
 *
 * These drive the real MainActivity (Robolectric + Compose) and assert state
 * transitions, not just compilation.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = PDFAllRounderApp::class, qualifiers = "w400dp-h1200dp")
class BehavioralFixesTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun skipStartupScreens() {
        try {
            composeTestRule.onNodeWithContentDescription("Confirm", ignoreCase = true).performClick()
            composeTestRule.waitForIdle()
        } catch (e: AssertionError) { /* already past */ }
        repeat(2) {
            try {
                composeTestRule.onNodeWithText("Next", ignoreCase = true).performClick()
                composeTestRule.waitForIdle()
            } catch (e: AssertionError) { /* already past */ }
        }
        try {
            composeTestRule.onNodeWithText("Start", ignoreCase = true).performClick()
            composeTestRule.waitForIdle()
        } catch (e: AssertionError) { /* already past */ }
    }

    /** Navigate to the Tools tab and wait until the tools grid is visible. */
    private fun goToTools() {
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithText("Tools", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Tools", ignoreCase = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithText("Merge PDF", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Dispatch the system back event through the activity's dispatcher. */
    private fun pressSystemBack() {
        composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        composeTestRule.waitForIdle()
    }

    // ── 1. Back navigation ──

    @Test
    fun back_from_merge_split_returns_to_file_list_and_does_not_exit() {
        composeTestRule.waitForIdle()
        skipStartupScreens()
        goToTools()

        composeTestRule.onNodeWithText("Merge PDF", ignoreCase = true).performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithText("Select PDFs to merge", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        pressSystemBack()

        // The app must NOT have exited: we land on the FileList screen (the
        // MergeSplit backTarget), and the activity is still alive.
        composeTestRule.onNodeWithText("PDF All", substring = true, ignoreCase = true).assertExists()
        assertFalse("activity must not be finishing after back", composeTestRule.activity.isFinishing)
        assertFalse("activity must not be destroyed after back", composeTestRule.activity.isDestroyed)
    }

    @Test
    fun back_from_image_to_pdf_returns_to_tools() {
        composeTestRule.waitForIdle()
        skipStartupScreens()
        goToTools()

        composeTestRule.onNodeWithText("Image to PDF", ignoreCase = true).performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithText("Select Images", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }

        pressSystemBack()

        // ImageToPdf backTarget is Tools.
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithText("Merge PDF", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    // ── 2. Split PDF tab ──

    @Test
    fun split_pdf_opens_on_split_tab_and_merge_pdf_on_merge_tab() {
        composeTestRule.waitForIdle()
        skipStartupScreens()
        goToTools()

        // Split PDF -> the Split tab must be preselected.
        composeTestRule.onNodeWithText("Split PDF", ignoreCase = true).performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithText("Source PDF path", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
        // The Merge tab content must NOT be shown while on the Split tab.
        assertTrue(
            "Merge content should be hidden on the Split tab",
            composeTestRule.onAllNodesWithText("Select PDFs to merge", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )

        // Back from MergeSplit -> FileList, then re-enter via Merge PDF.
        pressSystemBack()
        goToTools()
        composeTestRule.onNodeWithText("Merge PDF", ignoreCase = true).performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithText("Select PDFs to merge", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // The Split content must be hidden while on the Merge tab.
        assertTrue(
            "Split content should be hidden on the Merge tab",
            composeTestRule.onAllNodesWithText("Source PDF path", ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    // ── 3. Accessibility labels ──

    @Test
    fun tools_top_bar_icons_expose_content_descriptions() {
        composeTestRule.waitForIdle()
        skipStartupScreens()
        goToTools()

        composeTestRule.onNodeWithContentDescription("Premium").assertExists()
        composeTestRule.onNodeWithContentDescription("Scan to PDF").assertExists()
        composeTestRule.onNodeWithContentDescription("Back").assertExists()
    }

    // ── 4. Translation launcher fast-path gate ──

    @Test
    fun translation_launcher_detects_loadable_module_class() {
        assertTrue(
            "existing class must be loadable",
            TranslationFeatureLauncher.isClassAvailable("com.pdfallrounder.app.presentation.MainActivity")
        )
        assertFalse(
            "missing class must not be loadable",
            TranslationFeatureLauncher.isClassAvailable("com.pdfallrounder.app.nonexistent.MissingModuleActivity")
        )
    }
}
