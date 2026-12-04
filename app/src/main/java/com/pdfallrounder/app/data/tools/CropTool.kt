package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.IOException

/** Which pages a tool applies to. Indices are zero-based. */
sealed interface PageSelection {
    data object All : PageSelection
    data class Only(val indices: Set<Int>) : PageSelection
}

/** [box] is in fractions of each page as displayed (rotation applied). */
data class CropOptions(val box: ViewBox, val pages: PageSelection)

/** Pure crop-box math, kept separate so it can be unit-tested. */
object CropMath {
    /**
     * Absolute crop rect in unrotated PDF user space for [box] drawn on a page whose visible
     * area is [visible] (unrotated, possibly not starting at 0,0) and whose /Rotate is [rotationDeg].
     */
    fun cropRect(visible: PdfBox, rotationDeg: Int, box: ViewBox): PdfBox {
        val rel = BoxGeometry.viewToPdf(
            box,
            visible.right - visible.left,
            visible.top - visible.bottom,
            rotationDeg,
        )
        return PdfBox(
            visible.left + rel.left,
            visible.bottom + rel.bottom,
            visible.left + rel.right,
            visible.bottom + rel.top,
        )
    }
}

/**
 * Sets each selected page's /CropBox to the same on-screen box. Content outside the box is
 * hidden, not removed. Writes a new file; the input is never changed.
 */
object CropTool : PdfTool<CropOptions> {

    override suspend fun run(input: StagedInput, options: CropOptions, ctx: ToolContext): ToolResult {
        val renderer = PDFRenderer()
        try {
            openRenderer(renderer, input)
            val pageCount = renderer.pageCount
            val indices = when (val p = options.pages) {
                PageSelection.All -> (0 until pageCount).toList()
                is PageSelection.Only -> p.indices.filter { it in 0 until pageCount }.sorted()
            }
            require(indices.isNotEmpty()) { "No pages selected" }

            val target = ToolOutputWriter.targetFor(ctx.outputDir, input.displayName, "cropped")
            renderer.withExclusiveDocument { doc ->
                indices.forEachIndexed { n, i ->
                    ctx.ensureActive()
                    // The visible area, not the MediaBox: the box was drawn on a render of it,
                    // and it already accounts for an existing CropBox and a non-zero origin.
                    val b = NativePdfBridge.nativeGetPageBoundingBox(doc, i)
                        ?: throw IOException("Cannot read page ${i + 1} size")
                    val rotation = NativePdfBridge.nativeGetPageRotation(doc, i)
                    if (rotation < 0) throw IOException("Cannot read page ${i + 1} rotation")
                    val crop = CropMath.cropRect(PdfBox(b[0], b[1], b[2], b[3]), rotation, options.box)
                    if (!NativePdfBridge.nativeSetCropBox(doc, i, crop.left, crop.bottom, crop.right, crop.top)) {
                        throw IOException("Cannot crop page ${i + 1}")
                    }
                    ctx.reportProgress((n + 1f) / indices.size)
                }
                ToolOutputWriter.writeAtomically(target) { tmp ->
                    if (!NativePdfBridge.nativeSaveCopy(doc, tmp.absolutePath)) {
                        throw IOException("Could not save cropped PDF")
                    }
                }
            }
            PasswordCarrier.reapply(target, input.password)
            return ToolResult(listOf(target), pageCount)
        } finally {
            withContext(NonCancellable) { renderer.close() }
        }
    }
}

/** Opens [input] in [renderer], mapping failures to the same user messages as [PdfOpen]. */
internal suspend fun openRenderer(renderer: PDFRenderer, input: StagedInput) {
    val password = input.password
    val opened = if (password != null) {
        renderer.openWithPassword(input.file.absolutePath, password)
    } else {
        renderer.open(input.file.absolutePath)
    }
    if (opened.isSuccess) return
    throw if (NativePdfBridge.nativeGetLastError() == NativePdfBridge.ERR_PASSWORD) {
        ToolUserException(if (password == null) R.string.tool_enter_password else R.string.tool_error_wrong_password)
    } else {
        ToolUserException(R.string.tool_error_not_pdf)
    }
}
