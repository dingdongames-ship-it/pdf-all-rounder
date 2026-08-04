package com.pdfallrounder.app.data.document

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimal, dependency-free .docx writer.
 *
 * A .docx is a ZIP of OOXML parts; the only strictly required parts for a
 * text-only document are the content-types map, the package relationships,
 * and `word/document.xml`. This keeps export lean with zero extra libraries.
 */
object WordExportUtil {

    /** Write [text] (paragraphs split on '\n') as a valid .docx into [outFile]. */
    fun exportDocx(text: String, outFile: File): Boolean {
        val body = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
            append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>")
            // "".split returns [""] so an empty doc always gets one blank paragraph
            for (p in text.split("\n")) {
                append("<w:p><w:r><w:t xml:space=\"preserve\">")
                append(escapeXml(p))
                append("</w:t></w:r></w:p>")
            }
            append("</w:body></w:document>")
        }

        try {
            ZipOutputStream(FileOutputStream(outFile)).use { zip ->
                zip.putNextEntry(ZipEntry("[Content_Types].xml"))
                zip.write(CONTENT_TYPES.toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("_rels/.rels"))
                zip.write(RELS.toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write(body.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            return true
        } catch (e: Exception) {
            android.util.Log.w("WordExportUtil", "Export failed: ${e.message}")
            return false
        }
    }

    private fun escapeXml(s: String): String = buildString {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }

    private const val CONTENT_TYPES =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

    private const val RELS =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
}
