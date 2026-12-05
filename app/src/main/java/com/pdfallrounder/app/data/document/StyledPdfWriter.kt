package com.pdfallrounder.app.data.document

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes flowing, styled text into a real (searchable, selectable) PDF using only the
 * Android framework ([PdfDocument] + [StaticLayout]) — no third-party PDF library and no
 * licence obligations beyond the Android SDK itself.
 *
 * Units are PDF points (1/72 inch). Defaults to A4 portrait.
 */
class StyledPdfWriter(
    private val pageWidth: Int = 595,
    private val pageHeight: Int = 842,
    private val marginLeft: Float = 40f,
    private val marginRight: Float = 40f,
    private val marginTop: Float = 50f,
    private val marginBottom: Float = 50f,
    /** Small grey running header (left: title, right: date) and "Page N" footer. */
    private val headerTitle: String? = null
) {
    data class Style(
        val sizePt: Float = 11f,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val monospace: Boolean = false,
        val color: Int = Color.rgb(60, 60, 60),
        val spacingBefore: Float = 0f,
        val spacingAfter: Float = 4f,
        val indent: Float = 0f,
        val lineSpacing: Float = 1.25f
    )

    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var pageNo = 0
    private var y = 0f
    private val contentWidth get() = pageWidth - marginLeft - marginRight
    private val bottom get() = pageHeight - marginBottom
    private val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    private val chromePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8f; color = Color.rgb(160, 160, 160) }

    private fun paintFor(s: Style) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = s.sizePt
        color = s.color
        val styleFlags = when {
            s.bold && s.italic -> Typeface.BOLD_ITALIC
            s.bold -> Typeface.BOLD
            s.italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        typeface = Typeface.create(if (s.monospace) Typeface.MONOSPACE else Typeface.SANS_SERIF, styleFlags)
    }

    private fun ensurePage() {
        if (page == null) newPage()
    }

    private fun newPage() {
        finishPage()
        pageNo++
        val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNo).create()
        page = doc.startPage(info)
        canvas = page!!.canvas
        y = marginTop
    }

    private fun finishPage() {
        val p = page ?: return
        val c = canvas!!
        headerTitle?.let { title ->
            val hy = marginTop - 15f
            c.drawText(title.take(80), marginLeft, hy, chromePaint)
            val w = chromePaint.measureText(date)
            c.drawText(date, pageWidth - marginRight - w, hy, chromePaint)
            val footer = "Page $pageNo"
            c.drawText(footer, (pageWidth - chromePaint.measureText(footer)) / 2f, pageHeight - marginBottom + 25f, chromePaint)
        }
        doc.finishPage(p)
        page = null
        canvas = null
    }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int, s: Style): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(20))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, s.lineSpacing)
            .setIncludePad(false)
            .build()

    /** Draws one line of [l] at the current cursor, starting a new page when needed. */
    private fun drawLine(l: StaticLayout, i: Int, x: Float) {
        val h = (l.getLineBottom(i) - l.getLineTop(i)).toFloat()
        if (y + h > bottom) newPage()
        val c = canvas!!
        c.save()
        c.clipRect(x, y, x + l.width, y + h)
        c.translate(x, y - l.getLineTop(i))
        l.draw(c)
        c.restore()
        y += h
    }

    /** Adds a wrapped paragraph, flowing across pages line by line. */
    fun paragraph(text: String, style: Style = Style()) {
        ensurePage()
        y += style.spacingBefore
        val paint = paintFor(style)
        val x = marginLeft + style.indent
        val l = layout(text.ifEmpty { " " }, paint, (contentWidth - style.indent).toInt(), style)
        for (i in 0 until l.lineCount) drawLine(l, i, x)
        y += style.spacingAfter
    }

    /** Monospace code listing with right-aligned grey line numbers and wrapping. */
    fun code(lines: List<String>, sizePt: Float = 9f, lineNumbers: Boolean = true) {
        ensurePage()
        val codeStyle = Style(sizePt = sizePt, monospace = true, spacingAfter = 0f, lineSpacing = 1.15f)
        val numPaint = paintFor(codeStyle.copy(color = Color.rgb(150, 150, 150)))
        val codePaint = paintFor(codeStyle)
        val gutter = if (lineNumbers) numPaint.measureText("0000") + 8f else 0f
        val width = (contentWidth - gutter).toInt()
        for ((idx, line) in lines.withIndex()) {
            val l = layout(line.ifEmpty { " " }, codePaint, width, codeStyle)
            for (i in 0 until l.lineCount) {
                drawLine(l, i, marginLeft + gutter)
                if (lineNumbers && i == 0) {
                    // After a page break drawLine moved the line to the new page's top.
                    val top = y - (l.getLineBottom(0) - l.getLineTop(0))
                    val num = (idx + 1).toString()
                    val baseline = top + (l.getLineBaseline(0) - l.getLineTop(0))
                    canvas!!.drawText(num, marginLeft + gutter - 8f - numPaint.measureText(num), baseline, numPaint)
                }
            }
        }
        y += 8f
    }

    /** Light grey title banner with a subtitle, used above code listings. */
    fun banner(title: String, subtitle: String) {
        ensurePage()
        val tPaint = paintFor(Style(sizePt = 14f, bold = true, color = Color.rgb(33, 150, 243)))
        val sPaint = paintFor(Style(sizePt = 9f, italic = true, color = Color.rgb(120, 120, 120)))
        val h = 44f
        if (y + h > bottom) newPage()
        val c = canvas!!
        val bg = Paint().apply { color = Color.rgb(245, 245, 247) }
        val border = Paint().apply { color = Color.rgb(220, 220, 220); style = Paint.Style.STROKE; strokeWidth = 1f }
        c.drawRect(marginLeft, y, pageWidth - marginRight, y + h, bg)
        c.drawRect(marginLeft, y, pageWidth - marginRight, y + h, border)
        c.drawText(title.take(70), marginLeft + 10f, y + 20f, tPaint)
        c.drawText(subtitle, marginLeft + 10f, y + 35f, sPaint)
        y += h + 14f
    }

    val pageCount: Int get() = pageNo

    /**
     * Finish and write the PDF. Writes to a temporary file first and only replaces [output]
     * once the write completed, so a failure never leaves a truncated document behind.
     */
    fun writeTo(output: File) {
        ensurePage()
        finishPage()
        val tmp = File(output.parentFile, output.name + ".part")
        try {
            FileOutputStream(tmp).use { doc.writeTo(it) }
            if (output.exists() && !output.delete()) throw java.io.IOException("Cannot replace ${output.name}")
            if (!tmp.renameTo(output)) throw java.io.IOException("Cannot finalise ${output.name}")
        } finally {
            doc.close()
            if (tmp.exists()) tmp.delete()
        }
    }
}
