package com.pdfallrounder.app.presentation.ui.devtools

import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DevToolScreensATest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun type(label: String, text: String) {
        composeRule.onNodeWithText(label).performTextInput(text)
        composeRule.mainClock.advanceTimeBy(500)
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun jsonFormatsInput() {
        composeRule.setContent { JsonToolScreen(onLeave = {}) }
        type("Input", "{\"a\":1}")
        waitForText("\"a\": 1", substring = true)
    }

    @Test
    fun jsonInvalidShowsLineColumn() {
        composeRule.setContent { JsonToolScreen(onLeave = {}) }
        type("Input", "{\"a\":")
        waitForText("line 1", substring = true)
    }

    @Test
    fun base64EncodesText() {
        composeRule.setContent { Base64ToolScreen(onLeave = {}) }
        type("Input", "hello")
        waitForText("aGVsbG8=")
    }

    @Test
    fun hashShowsSha256OfAbc() {
        composeRule.setContent { HashToolScreen(onLeave = {}) }
        type("Input", "abc")
        waitForText("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        composeRule.onNodeWithContentDescription("Copy MD5").assertExists()
        composeRule.onNodeWithContentDescription("Copy SHA-512").assertExists()
    }

    @Test
    fun urlDecodeErrorShown() {
        composeRule.setContent { UrlToolScreen(onLeave = {}) }
        composeRule.onNodeWithText("Decode").performClick()
        type("Input", "%zz")
        waitForText("That text has invalid percent-encoding.")
    }

    @Test
    fun uuidGeneratesCount() {
        composeRule.setContent { UuidToolScreen(onLeave = {}) }
        composeRule.onNodeWithText("How many (1 to 100)").performTextReplacement("3")
        composeRule.onNodeWithText("Generate").performClick()
        composeRule.onNode(
            SemanticsMatcher("three UUID lines") { node ->
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                text != null && text.lines().size == 3 &&
                    text.lines().all { Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}").matches(it) }
            },
        ).assertExists()
    }

    @Test
    fun leaveReportsUse() {
        var left: Boolean? = null
        composeRule.setContent { JsonToolScreen(onLeave = { left = it }) }
        type("Input", "{\"a\":1}")
        waitForText("\"a\": 1", substring = true)
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(true, left)
    }

    @Test
    fun hashCopyPutsAllFourDigestsOnClipboard() {
        composeRule.setContent { HashToolScreen(onLeave = {}) }
        type("Input", "abc")
        waitForText("MD5: ", substring = true)
        composeRule.onNodeWithText("Copy").performClick()
        val cm = ApplicationProvider.getApplicationContext<Context>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val lines = cm.primaryClip!!.getItemAt(0).text.toString().lines()
        assertEquals(4, lines.size)
        assertEquals(listOf("MD5", "SHA-1", "SHA-256", "SHA-512"), lines.map { it.substringBefore(": ") })
        assertEquals(
            "SHA-256: ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            lines[2],
        )
    }

    @Test
    fun clearKeepsUsedState() {
        var left: Boolean? = null
        composeRule.setContent { JsonToolScreen(onLeave = { left = it }) }
        type("Input", "{\"a\":1}")
        waitForText("\"a\": 1", substring = true)
        composeRule.onNodeWithContentDescription("Clear").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(true, left)
    }

    @Test
    fun leaveOnFreshScreenReportsUnused() {
        var left: Boolean? = null
        composeRule.setContent { UrlToolScreen(onLeave = { left = it }) }
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(false, left)
    }
}
