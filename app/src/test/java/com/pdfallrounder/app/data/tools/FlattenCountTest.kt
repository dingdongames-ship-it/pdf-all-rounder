package com.pdfallrounder.app.data.tools

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FlattenCountTest {

    private val ctx = ToolContext(File("tmp"), {}, {}, File("out"))

    @Test
    fun failedPagesAreCountedNotIgnored() {
        val results = listOf(NativePdfBridge.FLATTEN_SUCCESS, NativePdfBridge.FLATTEN_FAIL, NativePdfBridge.FLATTEN_NOTHINGTODO, NativePdfBridge.FLATTEN_FAIL)

        val count = FlattenTool.flattenPages(results.size, ctx) { results[it] }

        assertEquals(FlattenTool.Count(flattened = 1, failed = 2), count)
    }

    @Test
    fun everyPageFailingIsAnErrorNotNothingToFlatten() {
        try {
            FlattenTool.requireSomethingFlattened(FlattenTool.Count(flattened = 0, failed = 3))
            fail("expected ToolUserException")
        } catch (e: ToolUserException) {
            assertEquals(R.string.tool_error_generic, e.userMessageRes)
        }
        try {
            FlattenTool.requireSomethingFlattened(FlattenTool.Count(flattened = 0, failed = 0))
            fail("expected ToolUserException")
        } catch (e: ToolUserException) {
            assertEquals(R.string.flatten_nothing, e.userMessageRes)
        }
    }

    @Test
    fun summaryNamesTheFailedPages() {
        val res = ApplicationProvider.getApplicationContext<Application>().resources
        assertNull(FlattenTool.summary(res, ToolResult(emptyList(), 4, failedPages = 0)))
        assertEquals("1 page couldn't be flattened.", FlattenTool.summary(res, ToolResult(emptyList(), 4, failedPages = 1)))
        assertEquals("2 pages couldn't be flattened.", FlattenTool.summary(res, ToolResult(emptyList(), 4, failedPages = 2)))
    }
}
