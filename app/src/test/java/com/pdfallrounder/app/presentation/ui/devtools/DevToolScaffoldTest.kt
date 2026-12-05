package com.pdfallrounder.app.presentation.ui.devtools

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.pdfallrounder.app.R
import com.pdfallrounder.app.devtools.DevToolException
import com.pdfallrounder.app.devtools.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DevToolScaffoldTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun copyPutsResultOnClipboard() {
        composeRule.setContent {
            DevToolScaffold("T", {}, result = "hello-result", error = null, busy = false, onClear = {}) {}
        }
        composeRule.onNodeWithText("Copy").performClick()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("hello-result", cm.primaryClip!!.getItemAt(0).text.toString())
        composeRule.onNodeWithText("Copied").assertIsDisplayed()
    }

    @Test
    fun sensitiveCopyIsFlagged() {
        composeRule.setContent {
            DevToolScaffold("T", {}, result = "secret", error = null, busy = false, onClear = {}, sensitive = true) {}
        }
        composeRule.onNodeWithText("Copy").performClick()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val extras = cm.primaryClip!!.description.extras
        assertTrue(extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
    }

    @Test
    fun errorIsShown() {
        composeRule.setContent {
            DevToolScaffold("T", {}, result = null, error = "Boom happened", busy = false, onClear = {}) {}
        }
        composeRule.onNodeWithText("Boom happened").assertIsDisplayed()
    }

    @Test
    fun oversizedInputShowsTooLarge() {
        try {
            checkSize("x".repeat(2_000_001))
            fail("expected TOO_LARGE")
        } catch (e: DevToolException) {
            assertEquals(ErrorKind.TOO_LARGE, e.kind)
        }
        checkSize("x".repeat(2_000_000))
        assertEquals(context.getString(R.string.devtools_too_large), context.getString(errorRes(ErrorKind.TOO_LARGE)))
    }

    @Test
    fun everyKindHasDistinctText() {
        val texts = ErrorKind.entries.map { context.getString(errorRes(it)) }
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test
    fun errorMessageNeverShowsDetailAndAddsPosition() {
        var plain = ""
        var positioned = ""
        composeRule.setContent {
            plain = errorMessage(DevToolException(ErrorKind.INVALID_JSON, null, null, "xyz"))
            positioned = errorMessage(DevToolException(ErrorKind.INVALID_JSON, 3, 7, "xyz"))
        }
        composeRule.waitForIdle()
        assertFalse(plain.contains("xyz"))
        assertFalse(positioned.contains("xyz"))
        assertTrue(positioned.contains("line 3") && positioned.contains("column 7"))
        assertFalse(plain.contains("line"))
    }

    @Test
    fun viewModelClearEmptiesInputs() {
        val vm = DevToolViewModel()
        vm.inputs["a"] = "b"
        vm.usedTool = true
        vm.clear()
        assertTrue(vm.inputs.isEmpty())
        assertFalse(vm.usedTool)
    }

    @Test
    fun hugeResultShowsTruncatedNoteAndDoesNotCrash() {
        val big = "a".repeat(MAX_DISPLAY_CHARS + 5_000)
        composeRule.setContent {
            DevToolScaffold("T", {}, result = big, error = null, busy = false, onClear = {}) {}
        }
        composeRule.onNodeWithText(context.getString(R.string.devtools_truncated)).assertExists()
    }

    @Test
    fun failedCopyShowsTooLargeSnackbar() {
        composeRule.setContent {
            DevToolScaffold(
                "T", {}, result = "r", error = null, busy = false, onClear = {},
                copier = { _, _, _ -> throw RuntimeException("TransactionTooLargeException") },
            ) {}
        }
        composeRule.onNodeWithText("Copy").performClick()
        composeRule.onNodeWithText("Result is too large to copy or share.").assertIsDisplayed()
    }
}
