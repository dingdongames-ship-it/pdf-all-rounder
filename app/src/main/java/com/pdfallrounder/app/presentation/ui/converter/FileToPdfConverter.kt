package com.pdfallrounder.app.presentation.ui.converter

import android.content.Context
import android.graphics.Color
import android.net.Uri
import com.pdfallrounder.app.data.document.StyledPdfWriter
import com.pdfallrounder.app.data.document.StyledPdfWriter.Style
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.regex.Pattern

/**
 * Converts HTML, JSON, XML and plain text into a PDF with real, selectable text.
 * Keeps headings, lists, block quotes, pretty-printed JSON/XML with line numbers and a
 * running header/footer. Built on the Android framework PDF writer ([StyledPdfWriter]);
 * no AGPL/commercial PDF library is involved.
 */
object FileToPdfConverter {

    private const val MAX_INPUT_CHARS = 8_000_000

    private val COLOR_PRIMARY = Color.rgb(33, 150, 243)
    private val COLOR_DARK_GRAY = Color.rgb(60, 60, 60)

    fun convertToPdf(
        context: Context,
        inputUri: Uri,
        mimeType: String,
        outputFilePath: String
    ): Boolean {
        return try {
            val rawContent = readUriContent(context, inputUri) ?: return false
            val fileName = getFileName(context, inputUri)
            val writer = StyledPdfWriter(headerTitle = fileName)

            when {
                mimeType.contains("html") || fileName.endsWith(".html", ignoreCase = true) || fileName.endsWith(".htm", ignoreCase = true) ->
                    renderHtml(writer, rawContent, fileName)
                mimeType.contains("json") || fileName.endsWith(".json", ignoreCase = true) -> {
                    writer.banner(fileName, "JSON Document")
                    writer.code(prettyPrintJson(rawContent).lines())
                }
                mimeType.contains("xml") || fileName.endsWith(".xml", ignoreCase = true) -> {
                    writer.banner(fileName, "XML Document")
                    writer.code(rawContent.lines())
                }
                else -> renderPlainText(writer, rawContent, fileName)
            }
            writer.writeTo(File(outputFilePath))
            true
        } catch (e: Exception) {
            android.util.Log.e("FileToPdfConverter", "Conversion failed: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun renderHtml(writer: StyledPdfWriter, html: String, fileName: String) {
        writer.paragraph(fileName, Style(sizePt = 18f, bold = true, color = COLOR_PRIMARY, spacingAfter = 12f))

        val cleanHtml = html
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")

        val blockPattern = Pattern.compile("<(h[1-6]|p|li|blockquote)[^>]*>(.*?)</\\1>", Pattern.CASE_INSENSITIVE or Pattern.DOTALL)
        val matcher = blockPattern.matcher(cleanHtml)
        var foundAny = false
        while (matcher.find()) {
            foundAny = true
            val tag = matcher.group(1)?.lowercase(Locale.ROOT) ?: "p"
            val inner = decodeHtmlEntities((matcher.group(2) ?: "").replace(Regex("<[^>]+>"), "")).trim()
            if (inner.isBlank()) continue
            when (tag) {
                "h1" -> writer.paragraph(inner, Style(sizePt = 16f, bold = true, color = Color.rgb(30, 30, 30), spacingBefore = 10f, spacingAfter = 6f))
                "h2" -> writer.paragraph(inner, Style(sizePt = 14f, bold = true, color = Color.rgb(50, 50, 50), spacingBefore = 8f, spacingAfter = 4f))
                "h3", "h4", "h5", "h6" -> writer.paragraph(inner, Style(sizePt = 12f, bold = true, color = Color.rgb(70, 70, 70), spacingBefore = 6f, spacingAfter = 3f))
                "li" -> writer.paragraph("•  $inner", Style(sizePt = 10.5f, color = COLOR_DARK_GRAY, indent = 10f, spacingAfter = 3f))
                "blockquote" -> writer.paragraph(inner, Style(sizePt = 10f, italic = true, color = Color.rgb(100, 100, 100), indent = 20f, spacingBefore = 4f, spacingAfter = 4f))
                else -> writer.paragraph(inner, Style(sizePt = 10.5f, color = COLOR_DARK_GRAY, spacingAfter = 6f))
            }
        }
        if (!foundAny) {
            val plain = decodeHtmlEntities(cleanHtml.replace(Regex("<[^>]+>"), "")).trim()
            for (line in plain.lines()) writer.paragraph(line, Style(sizePt = 11f, color = COLOR_DARK_GRAY, spacingAfter = 1f))
        }
    }

    private fun renderPlainText(writer: StyledPdfWriter, text: String, fileName: String) {
        writer.paragraph(fileName, Style(sizePt = 16f, bold = true, color = COLOR_PRIMARY, spacingAfter = 14f))
        for (line in text.replace("\r\n", "\n").lines()) {
            writer.paragraph(line, Style(sizePt = 11f, color = COLOR_DARK_GRAY, spacingAfter = 2f))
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
                // Bound memory use: refuse inputs over MAX_INPUT_CHARS instead of risking OOM.
                BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                    val buf = CharArray(8192)
                    val sb = StringBuilder()
                    while (true) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        sb.append(buf, 0, n)
                        if (sb.length > MAX_INPUT_CHARS) return null
                    }
                    sb.toString()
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

}
