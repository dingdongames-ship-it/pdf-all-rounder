package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** [keepIndices] are the zero-based pages to keep, in output order. */
data class RemoveBlankOptions(val keepIndices: IntArray)

/** Writes a copy of the PDF that contains only the pages in [RemoveBlankOptions.keepIndices]. */
class RemoveBlankPagesTool : PdfTool<RemoveBlankOptions> {

    override suspend fun run(input: StagedInput, options: RemoveBlankOptions, ctx: ToolContext): ToolResult {
        // Fail before any output exists.
        if (options.keepIndices.isEmpty()) throw ToolUserException(R.string.blank_cannot_remove_all)

        val doc = PdfOpen.open(input)
        try {
            ctx.ensureActive()
            val target = ToolOutputWriter.targetFor(ctx.outputDir, input.displayName, "no blank pages")
            ToolOutputWriter.writeAtomically(target) { tmp ->
                if (!NativePdfBridge.nativeExportPages(doc, options.keepIndices, tmp.absolutePath)) {
                    throw IOException("Could not export pages")
                }
            }
            PasswordCarrier.reapply(target, input.password)
            return ToolResult(listOf(target), options.keepIndices.size)
        } finally {
            NativePdfBridge.nativeCloseDocument(doc)
        }
    }
}

/**
 * Returns the zero-based indices of pages that look blank: no text and a dark-pixel ratio at or
 * below the allowance for [sensitivity] (0..1) in a 72-DPI render. Pages that fail to render are
 * never reported as blank.
 */
suspend fun detectBlankPages(file: File, password: String?, sensitivity: Float, ctx: ToolContext): List<Int> {
    val renderer = PDFRenderer()
    try {
        val opened = if (password != null) {
            renderer.openWithPassword(file.absolutePath, password)
        } else {
            renderer.open(file.absolutePath)
        }
        if (opened.isFailure) {
            throw if (NativePdfBridge.nativeGetLastError() == NativePdfBridge.ERR_PASSWORD) {
                ToolUserException(
                    if (password == null) R.string.tool_enter_password else R.string.tool_error_wrong_password,
                )
            } else {
                ToolUserException(R.string.tool_error_not_pdf)
            }
        }

        val count = renderer.pageCount
        val blank = ArrayList<Int>()
        for (i in 0 until count) {
            ctx.ensureActive()
            val bitmap = renderer.renderPageAtDpi(i, 72)
            if (bitmap != null) {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                bitmap.recycle()
                val ratio = BlankPageScorer.darkPixelRatio(pixels)
                // Skip the text lookup when the page already has visible content.
                if (ratio <= BlankPageScorer.ratioForSensitivity(sensitivity) &&
                    BlankPageScorer.isBlank(textCharCount(renderer, i), ratio, sensitivity)
                ) {
                    blank.add(i)
                }
            }
            ctx.reportProgress((i + 1f) / count)
        }
        return blank
    } finally {
        withContext(NonCancellable) { renderer.close() }
    }
}

/** Counts non-whitespace characters on page [index]; the text page never leaves the renderer's lock. */
private fun textCharCount(renderer: PDFRenderer, index: Int): Int =
    renderer.withExclusiveDocument { doc ->
        val textPage = NativePdfBridge.nativeLoadTextPage(doc, index)
        if (textPage == 0L) {
            0
        } else {
            try {
                NativePdfBridge.nativeGetPageText(textPage).count { !it.isWhitespace() }
            } finally {
                NativePdfBridge.nativeCloseTextPage(textPage)
            }
        }
    }
