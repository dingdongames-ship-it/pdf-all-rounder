package com.pdfallrounder.app.data.document

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipFile

/**
 * Lightweight, dependency-free text extraction for Office & plain-text files.
 *
 * Strategy per format:
 *  - .docx — unzip `word/document.xml`, collect `<w:t>` runs with `<w:p>` paragraph breaks.
 *  - .pptx — unzip every `ppt/slides/slideN.xml`, collect `<a:t>` runs.
 *  - .xlsx — resolve `xl/sharedStrings.xml` then walk each worksheet cell-by-cell
 *            (tab-separated cells, newline per row) so the dump stays readable.
 *  - .txt/.log/.md/.csv — BOM-aware UTF decode.
 *  - legacy .doc/.xls/.ppt (OLE2 binary) — best-effort printable-run scan
 *    (ASCII + UTF-16LE). Full fidelity needs Apache POI; this keeps the APK lean.
 *
 * All parsing is pure I/O — call from [Dispatchers.IO].
 */
object OfficeTextExtractor {

    /** Extract readable text from [file] based on its extension. Null = unsupported/failed. */
    fun extractText(file: File): String? {
        val ext = file.extension.lowercase()
        return try {
            when (ext) {
                "docx" -> extractDocx(file)
                "pptx" -> extractPptx(file)
                "xlsx" -> extractXlsx(file)
                "txt", "log", "md", "csv", "rtf" -> extractPlainText(file)
                "doc", "xls", "ppt" -> extractLegacyBinary(file)
                else -> null
            }
        } catch (e: Exception) {
            android.util.Log.w("OfficeTextExtractor", "Extraction failed for ${file.name}: ${e.message}")
            null
        }
    }

    // ── OOXML (zip + XML) ──

    private fun extractDocx(file: File): String? {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return null
            val body = collectTags(zip, entry.name, textTags = setOf("t"), blockTags = setOf("p"))
            return body.ifBlank { null }
        }
    }

    private fun extractPptx(file: File): String? {
        ZipFile(file).use { zip ->
            val slides = zip.entries().asSequence()
                .filter { it.name.startsWith("ppt/slides/slide") && it.name.endsWith(".xml") }
                .sortedBy { it.name }
                .toList()
            if (slides.isEmpty()) return null
            val sb = StringBuilder()
            for (entry in slides) {
                sb.append(collectTags(zip, entry.name, textTags = setOf("t"), blockTags = emptySet()))
                sb.append('\n')
            }
            return sb.toString().trim().ifBlank { null }
        }
    }

    private fun extractXlsx(file: File): String? {
        ZipFile(file).use { zip ->
            // 1) Shared strings (resolved via <v> indexes in sheets)
            val shared = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { entry ->
                val parser = Xml.newPullParser()
                parser.setInput(zip.getInputStream(entry), null)
                var inSi = false
                var inT = false
                val cur = StringBuilder()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (localTag(parser)) {
                            "si" -> { inSi = true; cur.setLength(0) }
                            "t" -> inT = true
                        }
                        XmlPullParser.TEXT -> if (inT) cur.append(parser.text ?: "")
                        XmlPullParser.END_TAG -> when (localTag(parser)) {
                            "t" -> inT = false
                            "si" -> { if (inSi) shared.add(cur.toString()); inSi = false }
                        }
                    }
                    event = parser.next()
                }
            }

            // 2) Worksheets in order — cell by cell
            val sheets = zip.entries().asSequence()
                .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedBy { it.name }
                .toList()
            if (sheets.isEmpty()) return null

            val all = StringBuilder()
            for (entry in sheets) {
                val parser = Xml.newPullParser()
                parser.setInput(zip.getInputStream(entry), null)
                var cellType = ""
                var inT = false
                var inV = false
                val cur = StringBuilder()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (localTag(parser)) {
                            "c" -> { cellType = parser.getAttributeValue(null, "t") ?: ""; cur.setLength(0) }
                            "t" -> inT = true
                            "v" -> inV = true
                        }
                        XmlPullParser.TEXT -> if (inT || inV) cur.append(parser.text ?: "")
                        XmlPullParser.END_TAG -> when (localTag(parser)) {
                            "t" -> inT = false
                            "v" -> inV = false
                            "c" -> {
                                val raw = cur.toString().trim()
                                val value = if (cellType == "s") {
                                    val idx = raw.toIntOrNull() ?: -1
                                    if (idx >= 0) shared.getOrNull(idx) ?: "" else ""
                                } else raw
                                if (value.isNotEmpty()) all.append(value).append('\t')
                            }
                            "row" -> if (all.isNotEmpty() && all.last() == '\t') {
                                all.setLength(all.length - 1)
                                all.append('\n')
                            }
                        }
                    }
                    event = parser.next()
                }
                all.append('\n')
            }
            return all.toString().trim().ifBlank { null }
        }
    }

    /** Stream an XML entry, collecting text inside [textTags], inserting newlines at [blockTags]. */
    private fun collectTags(
        zip: ZipFile,
        entryName: String,
        textTags: Set<String>,
        blockTags: Set<String>
    ): String {
        val entry = zip.getEntry(entryName) ?: return ""
        val sb = StringBuilder()
        val parser = Xml.newPullParser()
        parser.setInput(zip.getInputStream(entry), null)
        var insideText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = localTag(parser)
                    if (tag in textTags) insideText = true
                    else if (tag in blockTags && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                }
                XmlPullParser.TEXT -> if (insideText) sb.append(parser.text ?: "")
                XmlPullParser.END_TAG -> if (localTag(parser) in textTags) insideText = false
            }
            event = parser.next()
        }
        return sb.toString()
    }

    private fun localTag(parser: XmlPullParser): String =
        parser.name?.substringAfter(':')?.lowercase() ?: ""

    // ── Plain text ──

    private fun extractPlainText(file: File): String? {
        val bytes = file.readBytes()
        val text = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }
        return text.trim().ifBlank { null }
    }

    // ── Legacy OLE2 binary (best effort) ──

    private fun extractLegacyBinary(file: File): String? {
        val bytes = file.readBytes()
        val sb = StringBuilder()

        // ASCII printable runs
        var run = StringBuilder()
        for (b in bytes) {
            if (b.toInt() in 32..126) {
                run.append(b.toInt().toChar())
            } else {
                if (run.length >= 4) sb.append(run).append('\n')
                run = StringBuilder()
            }
        }
        if (run.length >= 4) sb.append(run).append('\n')

        // UTF-16LE printable runs
        val sb16 = StringBuilder()
        run = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            if (hi == 0 && lo in 32..126) {
                run.append(lo.toChar())
                i += 2
            } else {
                if (run.length >= 4) sb16.append(run).append('\n')
                run = StringBuilder()
                i += 1
            }
        }
        if (run.length >= 4) sb16.append(run)

        val result = (sb.toString() + sb16.toString()).trim()
        return result.ifBlank { null }
    }
}
