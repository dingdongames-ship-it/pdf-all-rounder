package com.pdfallrounder.app.data.tools

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class RedactFinalizerTest {

    @get:Rule val tmp = TemporaryFolder()

    @Before fun setUp() {
        PDFBoxResourceLoader.init(ApplicationProvider.getApplicationContext())
    }

    /** A page whose content stream is stored unfiltered, so its text is visible in the raw bytes. */
    private fun pageWithText(doc: PDDocument, text: String): PDPage {
        val page = PDPage()
        val stream = PDStream(doc)
        stream.createOutputStream().use { it.write("BT /F1 12 Tf 72 700 Td ($text) Tj ET".toByteArray()) }
        page.setContents(stream)
        doc.addPage(page)
        return page
    }

    private fun rawContains(f: File, s: String) = String(f.readBytes(), Charsets.ISO_8859_1).contains(s)

    private fun finish(input: File, outline: List<OutlineEntry> = emptyList()): File {
        val out = tmp.newFile()
        RedactFinalizer.finish(input, out, outline)
        return out
    }

    @Test fun metadataIsStripped() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            pageWithText(doc, "PUBLIC-0")
            doc.documentInformation = PDDocumentInformation().apply {
                title = "Confidential"; author = "Someone"; subject = "S"; keywords = "K"
                creator = "C"; producer = "P"
            }
            val xmp = PDMetadata(doc)
            xmp.createOutputStream().use { it.write("<x:xmpmeta>Confidential-XMP</x:xmpmeta>".toByteArray()) }
            doc.documentCatalog.metadata = xmp
            doc.save(input)
        }
        assertTrue(rawContains(input, "Confidential"))

        val out = finish(input)

        assertFalse(rawContains(out, "Confidential"))
        PDDocument.load(out).use { doc ->
            assertNull(doc.document.trailer.getDictionaryObject(COSName.INFO))
            assertNull(doc.documentCatalog.cosObject.getDictionaryObject(COSName.METADATA))
            assertEquals(1, doc.numberOfPages)
        }
    }

    @Test fun outlineIsApplied() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            pageWithText(doc, "A"); pageWithText(doc, "B")
            doc.save(input)
        }
        val entries = listOf(OutlineEntry(1, "One", 0, 0), OutlineEntry(2, "Two", 1, 0))
        val out = finish(input, entries)
        assertEquals(
            entries.map { it.title to it.pageIndex },
            readOutline(out, null).map { it.title to it.pageIndex },
        )
    }

    /**
     * Mirrors what PDFium leaves behind after a page is replaced: the old page dictionary is out
     * of the page tree but still reachable from a link on another page, and a reply comment
     * still points at a comment of the old page. None of it may reach the output.
     */
    @Test fun detachedPageAndItsAnnotationsAreDropped() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            val p0 = pageWithText(doc, "PUBLIC-0")
            val p1 = pageWithText(doc, "SECRET-1")
            val note = COSDictionary().apply {
                setItem(COSName.TYPE, COSName.ANNOT)
                setItem(COSName.SUBTYPE, COSName.getPDFName("Text"))
                setItem(COSName.RECT, COSArray().apply { repeat(4) { add(com.tom_roush.pdfbox.cos.COSInteger.get(10)) } })
                setItem(COSName.CONTENTS, COSString("SECRET-NOTE"))
                setItem(COSName.P, p1.cosObject)
            }
            p1.cosObject.setItem(COSName.ANNOTS, COSArray().apply { add(note) })
            val link = COSDictionary().apply {
                setItem(COSName.TYPE, COSName.ANNOT)
                setItem(COSName.SUBTYPE, COSName.getPDFName("Link"))
                setItem(COSName.RECT, COSArray().apply { repeat(4) { add(com.tom_roush.pdfbox.cos.COSInteger.get(20)) } })
                setItem(COSName.DEST, COSArray().apply { add(p1.cosObject); add(COSName.getPDFName("Fit")) })
            }
            val reply = COSDictionary().apply {
                setItem(COSName.TYPE, COSName.ANNOT)
                setItem(COSName.SUBTYPE, COSName.getPDFName("Text"))
                setItem(COSName.RECT, COSArray().apply { repeat(4) { add(com.tom_roush.pdfbox.cos.COSInteger.get(30)) } })
                setItem(COSName.getPDFName("IRT"), note)
                setItem(COSName.CONTENTS, COSString("reply"))
            }
            p0.cosObject.setItem(COSName.ANNOTS, COSArray().apply { add(link); add(reply) })
            // Replace page 1 with a blank page, as the tool does.
            doc.removePage(1)
            doc.addPage(PDPage())
            doc.save(input)
        }
        assertTrue(rawContains(input, "SECRET-1"))
        assertTrue(rawContains(input, "SECRET-NOTE"))

        val out = finish(input)

        assertFalse(rawContains(out, "SECRET-1"))
        assertFalse(rawContains(out, "SECRET-NOTE"))
        PDDocument.load(out).use { doc ->
            assertEquals(2, doc.numberOfPages)
            // The page-0 annotations themselves survive; only their references into the old page are cut.
            assertEquals(2, doc.getPage(0).annotations.size)
            assertTrue(rawContains(out, "PUBLIC-0"))
        }
    }

    @Test fun unreferencedObjectsAreNotWritten() {
        // Hand-written file with an orphan object (no reference to 5 0 obj anywhere).
        val objs = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] /Resources << >> /Contents 4 0 R >>",
            "<< /Length 0 >>\nstream\n\nendstream",
            "<< /Length 25 >>\nstream\nBT (SECRET-ORPHAN) Tj ET\nendstream",
        )
        val sb = StringBuilder("%PDF-1.7\n")
        val offs = ArrayList<Int>()
        objs.forEachIndexed { i, o -> offs.add(sb.length); sb.append("${i + 1} 0 obj\n$o\nendobj\n") }
        val xref = sb.length
        sb.append("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n")
        offs.forEach { sb.append(String.format("%010d 00000 n \n", it)) }
        sb.append("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        val input = tmp.newFile().apply { writeBytes(sb.toString().toByteArray(Charsets.ISO_8859_1)) }

        val out = finish(input)

        assertFalse(rawContains(out, "SECRET-ORPHAN"))
        PDDocument.load(out).use { assertEquals(1, it.numberOfPages) }
    }
}
