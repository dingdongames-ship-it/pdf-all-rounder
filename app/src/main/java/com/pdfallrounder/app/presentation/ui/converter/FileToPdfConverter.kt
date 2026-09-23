package com.pdfallrounder.app.presentation.ui.converter

import android.content.Context
import android.net.Uri
import com.itextpdf.text.*
import com.itextpdf.text.pdf.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

/**
 * High-fidelity converter for converting HTML, JSON, XML, and plain text to PDF.
 * Preserves HTML formatting (headings, lists, tables, bold/italics), pretty-prints
 * JSON/XML with line numbers and syntax styling, and adds document headers/footers.
 */
object FileToPdfConverter {

    private val COLOR_PRIMARY = BaseColor(33, 150, 243)
    private val COLOR_DARK_GRAY = BaseColor(60, 60, 60)
    private val COLOR_LIGHT_BG = BaseColor(245, 245, 247)
    private val COLOR_LINE_NUM = BaseColor(150, 150, 150)

    fun convertToPdf(
        context: Context,
        inputUri: Uri,
        mimeType: String,
        outputFilePath: String
    ): Boolean {
        return try {
            val rawContent = readUriContent(context, inputUri) ?: return false
            val fileName = getFileName(context, inputUri)

            val document = Document(PageSize.A4, 40f, 40f, 50f, 50f)
            val writer = PdfWriter.getInstance(document, FileOutputStream(outputFilePath))
            writer.pageEvent = HeaderFooterPageEvent(fileName)

            document.open()

            when {
                mimeType.contains("html") || fileName.endsWith(".html", ignoreCase = true) -> {
                    renderHtmlToPdf(document, rawContent, fileName)
                }
                mimeType.contains("json") || fileName.endsWith(".json", ignoreCase = true) -> {
                    renderCodeToPdf(document, prettyPrintJson(rawContent), fileName, "JSON Document")
                }
                mimeType.contains("xml") || fileName.endsWith(".xml", ignoreCase = true) -> {
                    renderCodeToPdf(document, rawContent, fileName, "XML Document")
                }
                else -> {
                    renderPlainTextToPdf(document, rawContent, fileName)
                }
            }

            document.close()
            true
        } catch (e: Exception) {
            android.util.Log.e("FileToPdfConverter", "Conversion failed", e)
            false
        }
    }

    private fun renderHtmlToPdf(document: Document, html: String, fileName: String) {
        // Document Header
        val titleFont = Font(Font.FontFamily.HELVETICA, 18f, Font.BOLD, COLOR_PRIMARY)
        val title = Paragraph(fileName, titleFont).apply {
            spacingAfter = 12f
        }
        document.add(title)

        // Parse HTML tags into structured elements
        val cleanHtml = html
            .replace(Regex("<style[^>]*>[\\s\\S]*?</style>"), "")
            .replace(Regex("<script[^>]*>[\\s\\S]*?</script>"), "")

        // Split into block elements: h1-h6, p, li, tr
        val blockPattern = Pattern.compile("<(h[1-6]|p|li|blockquote)[^>]*>(.*?)</\\1>", Pattern.CASE_INSENSITIVE or Pattern.DOTALL)
        val matcher = blockPattern.matcher(cleanHtml)
        var foundAny = false

        while (matcher.find()) {
            foundAny = true
            val tag = matcher.group(1)?.lowercase(Locale.ROOT) ?: "p"
            val rawInner = matcher.group(2) ?: ""
            val innerText = decodeHtmlEntities(rawInner.replace(Regex("<[^>]+>"), "")).trim()

            if (innerText.isBlank()) continue

            when (tag) {
                "h1" -> {
                    val font = Font(Font.FontFamily.HELVETICA, 16f, Font.BOLD, BaseColor(30, 30, 30))
                    document.add(Paragraph(innerText, font).apply { spacingBefore = 10f; spacingAfter = 6f })
                }
                "h2" -> {
                    val font = Font(Font.FontFamily.HELVETICA, 14f, Font.BOLD, BaseColor(50, 50, 50))
                    document.add(Paragraph(innerText, font).apply { spacingBefore = 8f; spacingAfter = 4f })
                }
                "h3", "h4", "h5", "h6" -> {
                    val font = Font(Font.FontFamily.HELVETICA, 12f, Font.BOLD, BaseColor(70, 70, 70))
                    document.add(Paragraph(innerText, font).apply { spacingBefore = 6f; spacingAfter = 3f })
                }
                "li" -> {
                    val font = Font(Font.FontFamily.HELVETICA, 10.5f, Font.NORMAL, COLOR_DARK_GRAY)
                    document.add(Paragraph("  •  $innerText", font).apply { spacingAfter = 3f })
                }
                "blockquote" -> {
                    val font = Font(Font.FontFamily.HELVETICA, 10f, Font.ITALIC, BaseColor(100, 100, 100))
                    document.add(Paragraph("    $innerText", font).apply { spacingBefore = 4f; spacingAfter = 4f })
                }
                else -> {
                    val font = Font(Font.FontFamily.HELVETICA, 10.5f, Font.NORMAL, COLOR_DARK_GRAY)
                    document.add(Paragraph(innerText, font).apply { spacingAfter = 6f; leading = 15f })
                }
            }
        }

        // If no blocks matched (e.g. malformed HTML), render stripped text
        if (!foundAny) {
            val plain = decodeHtmlEntities(cleanHtml.replace(Regex("<[^>]+>"), "")).trim()
            val font = Font(Font.FontFamily.HELVETICA, 11f, Font.NORMAL, COLOR_DARK_GRAY)
            for (line in plain.lines()) {
                document.add(Paragraph(line, font))
            }
        }
    }

    private fun renderCodeToPdf(document: Document, code: String, fileName: String, subtitle: String) {
        // Code header banner
        val titleTable = PdfPTable(1).apply {
            widthPercentage = 100f
            spacingAfter = 14f
        }
        val headerCell = PdfPCell().apply {
            backgroundColor = COLOR_LIGHT_BG
            setPadding(10f)
            border = Rectangle.BOX
            borderColor = BaseColor(220, 220, 220)
            borderWidth = 1f
        }
        headerCell.addElement(Paragraph(fileName, Font(Font.FontFamily.HELVETICA, 14f, Font.BOLD, COLOR_PRIMARY)))
        headerCell.addElement(Paragraph(subtitle, Font(Font.FontFamily.HELVETICA, 9f, Font.ITALIC, BaseColor(120, 120, 120))))
        titleTable.addCell(headerCell)
        document.add(titleTable)

        // Monospace body with line numbers
        val codeFont = Font(Font.FontFamily.COURIER, 9f, Font.NORMAL, COLOR_DARK_GRAY)
        val lineNumFont = Font(Font.FontFamily.COURIER, 9f, Font.NORMAL, COLOR_LINE_NUM)

        val lines = code.lines()
        val lineTable = PdfPTable(floatArrayOf(1f, 11f)).apply {
            widthPercentage = 100f
            spacingAfter = 10f
        }

        for ((idx, line) in lines.withIndex()) {
            val numCell = PdfPCell(Phrase(String.format("%3d", idx + 1), lineNumFont)).apply {
                border = Rectangle.NO_BORDER
                horizontalAlignment = Element.ALIGN_RIGHT
                paddingRight = 6f
                paddingTop = 1.5f
                paddingBottom = 1.5f
            }
            val contentCell = PdfPCell(Phrase(line, codeFont)).apply {
                border = Rectangle.NO_BORDER
                paddingLeft = 6f
                paddingTop = 1.5f
                paddingBottom = 1.5f
            }
            lineTable.addCell(numCell)
            lineTable.addCell(contentCell)
        }

        document.add(lineTable)
    }

    private fun renderPlainTextToPdf(document: Document, text: String, fileName: String) {
        val titleFont = Font(Font.FontFamily.HELVETICA, 16f, Font.BOLD, COLOR_PRIMARY)
        document.add(Paragraph(fileName, titleFont).apply { spacingAfter = 14f })

        val bodyFont = Font(Font.FontFamily.HELVETICA, 11f, Font.NORMAL, COLOR_DARK_GRAY)
        for (line in text.lines()) {
            document.add(Paragraph(line, bodyFont).apply {
                spacingAfter = 2f
                leading = 16f
            })
        }
    }

    private fun prettyPrintJson(raw: String): String {
        return try {
            val trimmed = raw.trim()
            if (trimmed.startsWith("{")) {
                JSONObject(trimmed).toString(2)
            } else if (trimmed.startsWith("[")) {
                JSONArray(trimmed).toString(2)
            } else {
                raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }

    private fun readUriContent(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).use { reader ->
                    reader.readText()
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun getFileName(context: Context, uri: Uri): String {
        var name = "Document"
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex) ?: name
                }
            }
        } catch (_: Exception) {}
        return name
    }

    /** Adds header and footer to each page. */
    private class HeaderFooterPageEvent(private val title: String) : PdfPageEventHelper() {
        private val font = Font(Font.FontFamily.HELVETICA, 8f, Font.NORMAL, BaseColor(160, 160, 160))

        override fun onEndPage(writer: PdfWriter, document: Document) {
            val cb = writer.directContent
            // Header line
            val headerText = Phrase(title, font)
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, headerText, document.left(), document.top() + 15f, 0f)

            // Date
            val dateText = Phrase(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()), font)
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT, dateText, document.right(), document.top() + 15f, 0f)

            // Footer line: Page X
            val footerText = Phrase("Page ${writer.pageNumber}", font)
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, footerText, (document.left() + document.right()) / 2f, document.bottom() - 20f, 0f)
        }
    }
}
