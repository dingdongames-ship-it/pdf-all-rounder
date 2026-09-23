package com.pdfallrounder.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pdfallrounder.app.presentation.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = PDFAllRounderApp::class, qualifiers = "w400dp-h1200dp")
class AppFlowTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun skipStartupScreens() {
        // 1. Language Screen — confirm the system-default language
        try {
            composeTestRule.onNodeWithContentDescription("Confirm", ignoreCase = true).performClick()
            composeTestRule.waitForIdle()
        } catch (e: AssertionError) {
            // Already past it (onboarding already completed on an earlier run)
        }

        // 2. Onboarding Screen — it has 3 pages: "Next", "Next", "Start"
        repeat(2) {
            try {
                composeTestRule.onNodeWithText("Next", ignoreCase = true).performClick()
                composeTestRule.waitForIdle()
            } catch (e: AssertionError) {
                // Might already be past onboarding
            }
        }
        try {
            composeTestRule.onNodeWithText("Start", ignoreCase = true).performClick()
            composeTestRule.waitForIdle()
        } catch (e: AssertionError) {}
    }

    @Test
    fun app_launches_and_shows_file_list() {
        composeTestRule.waitForIdle()
        skipStartupScreens()

        // "PDF All " is the first half of the "PDF All Rounder" app header
        // (rendered as two styled Text nodes) on the file list screen.
        composeTestRule.onNodeWithText("PDF All", substring = true, ignoreCase = true).assertExists()
    }

    @Test
    fun navigate_to_tools_screen() {
        composeTestRule.waitForIdle()
        skipStartupScreens()

        // Wait for the bottom navigation bar. Note: the nav items' icon content
        // descriptions (e.g. "Tools") only exist in the *unmerged* semantics tree
        // under Material3 NavigationBar/NavigationRail, so match the item's visible
        // label text instead, which merges into the clickable tab.
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule
                .onAllNodesWithText("Tools", ignoreCase = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        // Click the "Tools" tab and verify we land on the tools screen.
        composeTestRule.onNodeWithText("Tools", ignoreCase = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Merge PDF", ignoreCase = true).assertExists()
    }
}
