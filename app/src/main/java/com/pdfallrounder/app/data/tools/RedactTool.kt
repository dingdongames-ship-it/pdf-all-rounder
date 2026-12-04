package com.pdfallrounder.app.data.tools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

/** Boxes to black out, per zero-based page index, in fractions of each page as displayed. */
data class RedactOptions(val boxesByPage: Map<Int, List<ViewBox>>)

/** Pure planning, kept separate so it can be unit-tested. */
object RedactPlan {

    /**
     * [box] normalised (left < right, top < bottom) and clamped to the page, or null if nothing
     * of it is left on the page. A non-finite box is a bug, never silently skipped.
     */
    fun clamp(box: ViewBox): ViewBox? {
        val v = listOf(box.left, box.top, box.right, box.bottom)
        require(v.all { it.isFinite() }) { "Redaction box is not finite: $box" }
        val l = min(box.left, box.right).coerceIn(0f, 1f)
        val r = max(box.left, box.right).coerceIn(0f, 1f)
        val t = min(box.top, box.bottom).coerceIn(0f, 1f)
        val b = max(box.top, box.bottom).coerceIn(0f, 1f)
        if (r <= l || b <= t) return null
        return ViewBox(l, t, r, b)
    }

    /** The boxes that will be painted on [page]. */
    fun boxesFor(options: RedactOptions, page: Int): List<ViewBox> =
        options.boxesByPage[page].orEmpty().mapNotNull(::clamp)

    /** Sorted page indices with at least one box left after clamping. */
    fun pagesToRasterise(options: RedactOptions): List<Int> =
        options.boxesByPage.keys.filter { it >= 0 && boxesFor(options, it).isNotEmpty() }.sorted()

    fun boxCount(options: RedactOptions): Int =
        options.boxesByPage.keys.filter { it >= 0 }.sumOf { boxesFor(options, it).size }
}

/**
 * Permanent redaction. Every page with a box is replaced by a picture of itself (annotations and
 * form fields burnt in) with the boxes painted black, so nothing under a box survives as text,
 * vector or image data. Other pages are copied unchanged. The output has no document metadata;
 * bookmarks are kept. The input file is never written.
 */
object RedactTool : PdfTool<RedactOptions> {

    const val RENDER_DPI = 200
    const val JPEG_QUALITY = 90

    override suspend fun run(input: StagedInput, options: RedactOptions, ctx: ToolContext): ToolResult {
        val renderer = PDFRenderer()
        val saved = File(ctx.tempDir, "redact-${System.nanoTime()}.pdf")
        try {
            openRenderer(renderer, input)
            val pageCount = renderer.pageCount
            val pages = RedactPlan.pagesToRasterise(options).filter { it < pageCount }
            require(pages.isNotEmpty()) { "Nothing to redact" }

            // Copy every page into a new document before anything touches the source, so pages
            // that are not redacted keep their annotations and form fields. A new document also
            // has no Info dictionary.
            val out = renderer.withExclusiveDocument { src ->
                NativePdfBridge.nativeNewDocumentFromPages(src, IntArray(pageCount) { it })
            }
            if (out == 0L) throw IOException("Cannot copy pages")
            try {
                pages.forEachIndexed { n, i ->
                    ctx.ensureActive()
                    val jpeg = renderRedacted(renderer, i, RedactPlan.boxesFor(options, i))
                    replacePage(out, i, jpeg.bytes, jpeg.widthPt, jpeg.heightPt)
                    ctx.reportProgress((n + 1f) / (pages.size + 1))
                }
                ctx.ensureActive()
                if (!NativePdfBridge.nativeSaveCopy(out, saved.absolutePath)) {
                    throw IOException("Could not save redacted PDF")
                }
            } finally {
                NativePdfBridge.nativeCloseDocument(out)
            }

            val outline = try {
                readOutline(input.file, input.password)
            } catch (e: IOException) {
                emptyList() // Bookmarks are a nicety; pdfbox failing to read them must not block redaction.
            }
            val target = ToolOutputWriter.targetFor(ctx.outputDir, input.displayName, "redacted")
            // Always re-saved through pdfbox, even without bookmarks: PDFium keeps each replaced
            // page as an unreferenced object, and copying its file would ship the original text.
            ToolOutputWriter.writeAtomically(target) { tmp -> RedactFinalizer.finish(saved, tmp, outline) }
            PasswordCarrier.reapply(target, input.password)
            ctx.reportProgress(1f)
            return ToolResult(listOf(target), pageCount)
        } finally {
            withContext(NonCancellable) { renderer.close() }
            saved.delete()
        }
    }

    private class PageImage(val bytes: ByteArray, val widthPt: Float, val heightPt: Float)

    /**
     * Burns page [i]'s annotations into the renderer's in-memory copy (the render skips
     * annotations), renders it, paints [boxes] black and returns it as a JPEG with the page's
     * displayed size in points.
     */
    private suspend fun renderRedacted(renderer: PDFRenderer, i: Int, boxes: List<ViewBox>): PageImage {
        var rotation = 0
        var bbox = FloatArray(0)
        renderer.withExclusiveDocument { src ->
            rotation = NativePdfBridge.nativeGetPageRotation(src, i)
            if (rotation < 0) throw IOException("Cannot read page ${i + 1} rotation")
            bbox = NativePdfBridge.nativeGetPageBoundingBox(src, i)
                ?: throw IOException("Cannot read page ${i + 1} size")
            if (NativePdfBridge.nativeFlattenPage(src, i) == NativePdfBridge.FLATTEN_FAIL) {
                throw IOException("Cannot flatten page ${i + 1}")
            }
        }
        val w = bbox[2] - bbox[0]
        val h = bbox[3] - bbox[1]
        if (!(w > 0f && h > 0f)) throw IOException("Page ${i + 1} has no area")

        val bitmap = renderer.renderPageAtDpi(i, RENDER_DPI) ?: throw IOException("Cannot render page ${i + 1}")
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint().apply {
                color = 0xFF000000.toInt()
                style = Paint.Style.FILL
                isAntiAlias = false
            }
            for (box in boxes) {
                // pdfToBitmapRect rounds outwards, so a box never shrinks on the bitmap.
                val rect = BoxGeometry.pdfToBitmapRect(
                    BoxGeometry.viewToPdf(box, w, h, rotation), w, h, rotation, bitmap.width, bitmap.height,
                )
                canvas.drawRect(rect, paint)
            }
            val jpeg = ByteArrayOutputStream()
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, jpeg)) {
                throw IOException("Cannot encode page ${i + 1}")
            }
            val quarter = rotation % 180 != 0
            return PageImage(jpeg.toByteArray(), if (quarter) h else w, if (quarter) w else h)
        } finally {
            bitmap.recycle()
        }
    }

    private fun replacePage(out: Long, i: Int, jpeg: ByteArray, widthPt: Float, heightPt: Float) {
        val before = NativePdfBridge.nativeGetPageCount(out)
        NativePdfBridge.nativeDeletePage(out, i)
        // nativeDeletePage reports success even when nothing was deleted; check the count.
        if (NativePdfBridge.nativeGetPageCount(out) != before - 1) throw IOException("Cannot remove page ${i + 1}")
        if (!NativePdfBridge.nativeInsertJpegPage(out, i, widthPt, heightPt, jpeg)) {
            throw IOException("Cannot insert redacted page ${i + 1}")
        }
    }
}
