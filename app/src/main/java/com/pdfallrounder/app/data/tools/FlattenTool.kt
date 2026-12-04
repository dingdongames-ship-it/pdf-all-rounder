package com.pdfallrounder.app.data.tools

import android.content.res.Resources
import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import java.io.IOException

/** Bakes form answers and comments into the page content so they can no longer be edited. */
object FlattenTool : PdfTool<Unit> {

    data class Count(val flattened: Int, val failed: Int)

    override suspend fun run(input: StagedInput, options: Unit, ctx: ToolContext): ToolResult {
        val doc = PdfOpen.open(input)
        try {
            val pageCount = NativePdfBridge.nativeGetPageCount(doc)
            val count = flattenPages(pageCount, ctx) { i -> NativePdfBridge.nativeFlattenPage(doc, i) }
            // Nothing changed: fail before any output file exists.
            requireSomethingFlattened(count)

            val target = ToolOutputWriter.targetFor(ctx.outputDir, input.displayName, "flattened")
            ctx.writeOutput(target) { tmp ->
                if (!NativePdfBridge.nativeSaveCopy(doc, tmp.absolutePath)) {
                    throw IOException("Could not save flattened PDF")
                }
            }
            PasswordCarrier.reapply(target, input.password)
            return ToolResult(listOf(target), pageCount, failedPages = count.failed)
        } finally {
            NativePdfBridge.nativeCloseDocument(doc)
        }
    }

    /** Flattens every page with [flattenPage], counting the pages that changed and those that failed. */
    internal fun flattenPages(pageCount: Int, ctx: ToolContext, flattenPage: (Int) -> Int): Count {
        var flattened = 0
        var failed = 0
        for (i in 0 until pageCount) {
            ctx.ensureActive()
            when (flattenPage(i)) {
                NativePdfBridge.FLATTEN_SUCCESS -> flattened++
                NativePdfBridge.FLATTEN_FAIL -> failed++
            }
            ctx.reportProgress((i + 1f) / pageCount)
        }
        return Count(flattened, failed)
    }

    /** No page changed: either there was nothing to flatten, or every page that had something failed. */
    internal fun requireSomethingFlattened(count: Count) {
        if (count.flattened > 0) return
        throw ToolUserException(if (count.failed > 0) R.string.tool_error_generic else R.string.flatten_nothing)
    }

    /** "N pages couldn't be flattened." for the result screen, or null when every page worked. */
    fun summary(resources: Resources, result: ToolResult): String? =
        result.failedPages.takeIf { it > 0 }?.let {
            resources.getQuantityString(R.plurals.flatten_pages_failed, it, it)
        }
}
