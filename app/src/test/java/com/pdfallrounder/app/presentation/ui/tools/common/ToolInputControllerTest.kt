package com.pdfallrounder.app.presentation.ui.tools.common

import android.app.Application
import android.net.Uri
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolUserException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ToolInputControllerTest {

    @get:Rule val tmp = TemporaryFolder()

    private val uri: Uri = Uri.parse("content://test/doc.pdf")

    /** Opens without a password unless [password] is set, and then only with it. */
    private fun checker(password: String? = null): suspend (StagedInput) -> Int? = { input ->
        when {
            password == null -> null
            input.password == null -> R.string.tool_enter_password
            input.password == password -> null
            else -> R.string.tool_error_wrong_password
        }
    }

    private fun controller(
        stage: suspend (Uri, String) -> File = { _, _ -> tmp.newFile() },
        check: suspend (StagedInput) -> Int? = checker(),
    ) = ToolInputController(stage, check, deleteFile = { it.delete() })

    @Test
    fun stagingFailureIsShownInsteadOfSwallowed() = runTest {
        val c = controller(stage = { _, _ -> throw ToolUserException(R.string.tool_error_not_pdf) })

        c.pick(uri, "doc.pdf")

        assertEquals(R.string.tool_error_not_pdf, c.errorRes)
        assertNull(c.picked)
    }

    @Test
    fun unexpectedStagingFailureIsShownToo() = runTest {
        val c = controller(stage = { _, _ -> throw IllegalStateException("boom") })

        c.pick(uri, "doc.pdf")

        assertEquals(R.string.tool_error_not_pdf, c.errorRes)
    }

    @Test
    fun corruptFileShowsErrorAndDismissingLetsTheUserPickAgain() = runTest {
        val staged = tmp.newFile("bad.pdf")
        val c = controller(stage = { _, _ -> staged }, check = { R.string.tool_error_not_pdf })

        c.pick(uri, "bad.pdf")

        assertEquals(R.string.tool_error_not_pdf, c.errorRes)
        assertNull(c.picked)
        assertFalse(staged.exists())

        c.dismissError()
        assertNull(c.errorRes)
        assertNull(c.picked)
    }

    @Test
    fun wrongPasswordKeepsAskingAndTheRightOneUnlocks() = runTest {
        val c = controller(check = checker(password = "good"))

        c.pick(uri, "locked.pdf")
        assertTrue(c.needsPassword)
        assertFalse(c.wrongPassword)

        c.enterPassword("bad")
        assertTrue(c.needsPassword)
        assertTrue(c.wrongPassword)
        assertNull(c.picked!!.password)

        c.enterPassword("good")
        assertFalse(c.needsPassword)
        assertFalse(c.wrongPassword)
        assertEquals("good", c.picked!!.password)
    }

    @Test
    fun aLaterWrongPasswordFailureClearsThePasswordAndAsksAgain() = runTest {
        val c = controller(check = checker(password = "good"))
        c.pick(uri, "locked.pdf")
        c.enterPassword("good")

        c.reportOpenFailure(R.string.tool_error_wrong_password)

        assertTrue(c.needsPassword)
        assertTrue(c.wrongPassword)
        assertNull(c.picked!!.password)
        assertNull(c.errorRes)
    }

    @Test
    fun aLaterOpenFailureIsShownAsAnError() = runTest {
        val c = controller()
        c.pick(uri, "doc.pdf")

        c.reportOpenFailure(R.string.tool_error_not_pdf)

        assertEquals(R.string.tool_error_not_pdf, c.errorRes)
    }
}
