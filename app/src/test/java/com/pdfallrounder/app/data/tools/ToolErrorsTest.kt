package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ToolErrorsTest {

    @Test
    fun userExceptionKeepsItsMessage() = runTest {
        val r = ToolErrors.catching { throw ToolUserException(R.string.tool_error_wrong_password) }
        assertEquals(R.string.tool_error_wrong_password, r.exceptionOrNull()?.let(ToolErrors::messageFor))
    }

    @Test
    fun anyOtherFailureIsGeneric() = runTest {
        val r = ToolErrors.catching { throw IllegalStateException("render failed") }
        assertEquals(R.string.tool_error_generic, r.exceptionOrNull()?.let(ToolErrors::messageFor))
        val oom = ToolErrors.catching { throw OutOfMemoryError() }
        assertEquals(R.string.tool_error_generic, oom.exceptionOrNull()?.let(ToolErrors::messageFor))
    }

    @Test
    fun cancellationIsRethrown() = runTest {
        try {
            ToolErrors.catching { throw CancellationException("left the screen") }
            fail("expected CancellationException")
        } catch (_: CancellationException) {
        }
    }

    @Test
    fun successIsPassedThrough() = runTest {
        assertEquals(listOf(1, 2), ToolErrors.catching { listOf(1, 2) }.getOrNull())
    }

    @Test
    fun passwordMessagesAreRecognised() {
        assertTrue(ToolErrors.isPasswordMessage(R.string.tool_enter_password))
        assertTrue(ToolErrors.isPasswordMessage(R.string.tool_error_wrong_password))
        assertFalse(ToolErrors.isPasswordMessage(R.string.tool_error_not_pdf))
    }
}
