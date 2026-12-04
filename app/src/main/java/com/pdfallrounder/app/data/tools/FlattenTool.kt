package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import java.io.IOException

/** Bakes form answers and comments into the page content so they can no longer be edited. */
object FlattenTool : PdfTool<Unit> {

    override suspend fun run(input: StagedInput, options: Unit, ctx: ToolContext): ToolResult {
        val doc = PdfOpen.open(input)
        try {
            val pageCount = NativePdfBridge.nativeGetPageCount(doc)
            var flattened = 0
            for (i in 0 until pageCount) {
                ctx.ensureActive()
                if (NativePdfBridge.nativeFlattenPage(doc, i) == NativePdfBridge.FLATTEN_SUCCESS) flattened++
                ctx.reportProgress((i + 1f) / pageCount)
            }
            // Nothing changed: fail before any output file exists.
            if (flattened == 0) throw ToolUserException(R.string.flatten_nothing)

            val target = ToolOutputWriter.targetFor(ctx.outputDir, input.displayName, "flattened")
            ToolOutputWriter.writeAtomically(target) { tmp ->
                if (!NativePdfBridge.nativeSaveCopy(doc, tmp.absolutePath)) {
                    throw IOException("Could not save flattened PDF")
                }
            }
            PasswordCarrier.reapply(target, input.password)
            return ToolResult(listOf(target), pageCount)
        } finally {
            NativePdfBridge.nativeCloseDocument(doc)
        }
    }
}
