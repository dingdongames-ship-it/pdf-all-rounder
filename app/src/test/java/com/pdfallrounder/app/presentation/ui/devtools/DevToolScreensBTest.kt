package com.pdfallrounder.app.presentation.ui.devtools

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.pdfallrounder.app.devtools.DevToolException
import com.pdfallrounder.app.devtools.RegexFlag
import com.pdfallrounder.app.devtools.RegexResponse
import com.pdfallrounder.app.devtools.RegexRunner
import com.pdfallrounder.app.devtools.RegexTester
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Runs the matcher in the test JVM. Only tests may do this; the app uses the worker process. */
private class InProcessRunner : RegexRunner {
    override suspend fun run(pattern: String, flags: Set<RegexFlag>, text: String): RegexResponse = try {
        RegexResponse.Done(RegexTester.run(pattern, flags, text))
    } catch (e: DevToolException) {
        RegexResponse.Rejected(e.kind)
    }
}

private class FixedRunner(private val response: RegexResponse) : RegexRunner {
    override suspend fun run(pattern: String, flags: Set<RegexFlag>, text: String) = response
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DevToolScreensBTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val originalZone = TimeZone.getDefault()

    @After
    fun restoreZone() {
        TimeZone.setDefault(originalZone)
    }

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
    fun regexHighlightsCount() {
        composeRule.setContent { RegexToolScreen(onLeave = {}, runner = InProcessRunner()) }
        type("Pattern", "\\d")
        type("Test text", "a1b2")
        waitForText("2 matches")
    }

    @Test
    fun regexShowsGroups() {
        composeRule.setContent { RegexToolScreen(onLeave = {}, runner = InProcessRunner()) }
        type("Pattern", "(a)(b)?")
        type("Test text", "a")
        waitForText("1 match")
        waitForText("Group 2", substring = true)
        waitForText("(no value)", substring = true)
    }

    @Test
    fun regexInvalidShowsError() {
        composeRule.setContent { RegexToolScreen(onLeave = {}, runner = InProcessRunner()) }
        type("Pattern", "(")
        type("Test text", "abc")
        waitForText("That regular expression is not valid.")
    }

    @Test
    fun regexTimeoutShowsMessageAndHint() {
        composeRule.setContent { RegexToolScreen(onLeave = {}, runner = FixedRunner(RegexResponse.TimedOut)) }
        type("Pattern", "(a+)+$")
        type("Test text", "aaaa!")
        waitForText("This took too long and was stopped.")
        waitForText("possessive quantifiers", substring = true)
    }

    @Test
    fun regexRunnerFailureShowsMessage() {
        composeRule.setContent { RegexToolScreen(onLeave = {}, runner = FixedRunner(RegexResponse.Failed)) }
        type("Pattern", "a")
        type("Test text", "a")
        waitForText("The regex checker could not run. Try again.")
    }

    @Test
    fun diffShowsAddedAndRemoved() {
        composeRule.setContent { DiffToolScreen(onLeave = {}) }
        type("Original", "a\nb")
        type("Changed", "a\nc")
        composeRule.onNodeWithText("Compare").performClick()
        waitForText("- b")
        waitForText("+ c")
    }

    private fun clipboardLines(): List<String> {
        val cm = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        return cm.primaryClip!!.getItemAt(0).text.toString().lines()
    }

    @Test
    fun regexCopyPutsMatchesAndGroupsOnClipboard() {
        composeRule.setContent { RegexToolScreen(onLeave = {}, runner = InProcessRunner()) }
        type("Pattern", "(a)(b)?")
        type("Test text", "ab a")
        waitForText("2 matches")
        composeRule.onNodeWithText("Copy").performClick()
        assertEquals(
            listOf(
                "Match 1: ab", "  Group 1: a", "  Group 2: b",
                "Match 2: a", "  Group 1: a", "  Group 2: (no value)",
            ),
            clipboardLines(),
        )
    }

    @Test
    fun diffCopyPutsUnifiedLinesOnClipboard() {
        composeRule.setContent { DiffToolScreen(onLeave = {}) }
        type("Original", "a\nb")
        type("Changed", "a\nc")
        composeRule.onNodeWithText("Compare").performClick()
        waitForText("+ c")
        composeRule.onNodeWithText("Copy").performClick()
        assertEquals(listOf(" a", "-b", "+c"), clipboardLines())
    }

    @Test
    fun jwtShowsPayloadAndWarning() {
        composeRule.setContent { JwtToolScreen(onLeave = {}) }
        waitForText("Signature is not checked", substring = true)
        type(
            "Token",
            "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkpvaG4gRG9lIiwiaWF0IjoxNTE2MjM5MDIyfQ." +
                "SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c",
        )
        waitForText("John Doe", substring = true)
        waitForText("Issued: ", substring = true)
        waitForText("Signature is not checked", substring = true)
    }

    @Test
    fun jwtInvalidShowsError() {
        composeRule.setContent { JwtToolScreen(onLeave = {}) }
        type("Token", "abc")
        waitForText("That is not a valid JWT.")
    }

    @Test
    fun timestampZeroUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        composeRule.setContent { TimestampToolScreen(onLeave = {}) }
        type("Unix timestamp", "0")
        waitForText("1970-01-01 00:00:00 UTC")
    }

    @Test
    fun timestampMillisAreDetected() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        composeRule.setContent { TimestampToolScreen(onLeave = {}) }
        type("Unix timestamp", "1700000000000")
        waitForText("2023-11-14 22:13:20 UTC")
    }

    @Test
    fun timestampReverseGivesSecondsAndMillis() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        composeRule.setContent { TimestampToolScreen(onLeave = {}) }
        type("Date and time (yyyy-MM-dd HH:mm:ss)", "1970-01-01 00:01:00")
        waitForText("Seconds: 60")
        waitForText("Milliseconds: 60000")
    }

    @Test
    fun textCaseSnake() {
        composeRule.setContent { TextCaseToolScreen(onLeave = {}) }
        type("Input", "Hello World")
        composeRule.onNodeWithText("snake_case").performScrollTo().performClick()
        waitForText("hello_world")
        waitForText("Characters: 11", substring = true)
    }

    @Test
    fun leaveReportsUse() {
        var left: Boolean? = null
        composeRule.setContent { TextCaseToolScreen(onLeave = { left = it }) }
        type("Input", "Hello World")
        waitForText("HELLO WORLD")
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(true, left)
    }
}
