package com.pdfallrounder.app.data.tools

import androidx.test.core.app.ApplicationProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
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

    /** Raw bytes plus every stream inflated. */
    private fun deepText(f: File): String {
        val data = f.readBytes()
        val raw = String(data, Charsets.ISO_8859_1)
        val sb = StringBuilder(raw)
        var i = 0
        while (true) {
            i = raw.indexOf("stream", i)
            if (i < 0) break
            if (i >= 3 && raw.startsWith("end", i - 3)) { i += 6; continue }
            var s = i + 6
            if (s < raw.length && raw[s] == '\r') s++
            if (s < raw.length && raw[s] == '\n') s++
            val e = raw.indexOf("endstream", s)
            if (e < 0) break
            try {
                val inf = java.util.zip.Inflater()
                inf.setInput(data, s, e - s)
                val buf = ByteArray(8192)
                val bo = java.io.ByteArrayOutputStream()
                while (!inf.finished()) {
                    val k = inf.inflate(buf)
                    if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break
                    bo.write(buf, 0, k)
                }
                inf.end()
                sb.append(' ').append(String(bo.toByteArray(), Charsets.ISO_8859_1))
            } catch (_: java.util.zip.DataFormatException) {
            }
            i = e + 9
        }
        return sb.toString()
    }

    private fun flateStream(doc: PDDocument, text: String) =
        PDStream(doc, java.io.ByteArrayInputStream(text.toByteArray()), COSName.FLATE_DECODE).cosObject

    private fun annot(subtype: String) = COSDictionary().apply {
        setItem(COSName.TYPE, COSName.ANNOT)
        setItem(COSName.SUBTYPE, COSName.getPDFName(subtype))
        setItem(COSName.RECT, COSArray().apply { repeat(4) { add(com.tom_roush.pdfbox.cos.COSInteger.get(10)) } })
    }

    /**
     * PDFium copies /Parent, /Prev and /First with stale object numbers that can name a stream of
     * a replaced page. Simulated here by pointing them at bare streams holding secret text.
     */
    @Test fun staleParentPrevFirstAreDroppedButOwnPopupIsKept() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            val page = PDPage()
            page.setContents(PDStream(doc, java.io.ByteArrayInputStream("BT (PUBLIC-STREAM) Tj ET".toByteArray()), COSName.FLATE_DECODE))
            doc.addPage(page)
            val note = annot("Text")
            val popup = annot("Popup").apply { setItem(COSName.PARENT, note) }
            note.setItem(COSName.getPDFName("Popup"), popup)
            val strayPopup = annot("Popup").apply { setItem(COSName.PARENT, flateStream(doc, "SECRET-STREAM")) }
            val widget = annot("Widget").apply { setItem(COSName.PARENT, flateStream(doc, "SECRET-WIDGET")) }
            val reply = annot("Text").apply { setItem(COSName.getPDFName("IRT"), flateStream(doc, "SECRET-IRT")) }
            val nested = COSDictionary().apply {
                setItem(COSName.getPDFName("Prev"), flateStream(doc, "SECRET-PREV"))
                setItem(COSName.getPDFName("First"), flateStream(doc, "SECRET-FIRST"))
            }
            note.setItem(COSName.getPDFName("Extra"), nested)
            page.cosObject.setItem(COSName.ANNOTS, COSArray().apply { add(note); add(popup); add(strayPopup); add(widget); add(reply) })
            doc.save(input)
        }
        val before = deepText(input)
        listOf("SECRET-STREAM", "SECRET-WIDGET", "SECRET-IRT", "SECRET-PREV", "SECRET-FIRST").forEach {
            assertTrue(it, before.contains(it))
        }

        val out = finish(input)

        val after = deepText(out)
        assertTrue(after.contains("PUBLIC-STREAM")) // positive control: compressed text is searched
        listOf("SECRET-STREAM", "SECRET-WIDGET", "SECRET-IRT", "SECRET-PREV", "SECRET-FIRST").forEach {
            assertFalse(it, after.contains(it))
        }
        PDDocument.load(out).use { doc ->
            val annots = doc.getPage(0).cosObject.getDictionaryObject(COSName.ANNOTS) as COSArray
            assertEquals(5, annots.size())
            val note = annots.getObject(0) as COSDictionary
            val popup = annots.getObject(1) as COSDictionary
            assertTrue(popup.getDictionaryObject(COSName.PARENT) === note)
            assertTrue(note.getDictionaryObject(COSName.getPDFName("Popup")) === popup)
            assertEquals(1, doc.numberOfPages) // the page tree is intact
        }
    }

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

    /** An uncompressed 8-bit gray image whose pixel bytes spell [marker], so its data is findable. */
    private fun grayImage(doc: PDDocument, marker: String): COSStream {
        val bytes = marker.repeat(8).toByteArray(Charsets.US_ASCII)
        return doc.document.createCOSStream().apply {
            setItem(COSName.TYPE, COSName.XOBJECT)
            setItem(COSName.SUBTYPE, COSName.IMAGE)
            setInt(COSName.WIDTH, bytes.size)
            setInt(COSName.HEIGHT, 1)
            setInt(COSName.BITS_PER_COMPONENT, 8)
            setItem(COSName.COLORSPACE, COSName.DEVICEGRAY)
            createOutputStream().use { it.write(bytes) }
        }
    }

    private fun contentStream(doc: PDDocument, ops: String): COSStream =
        doc.document.createCOSStream().apply { createOutputStream().use { it.write(ops.toByteArray()) } }

    private fun form(doc: PDDocument, ops: String, resources: COSDictionary?): COSStream =
        contentStream(doc, ops).apply {
            setItem(COSName.TYPE, COSName.XOBJECT)
            setItem(COSName.SUBTYPE, COSName.FORM)
            setItem(COSName.BBOX, COSArray().apply { listOf(0, 0, 100, 100).forEach { add(COSInteger.get(it.toLong())) } })
            if (resources != null) setItem(COSName.RESOURCES, resources)
        }

    /**
     * PDFium's page import keeps a /Resources dictionary shared between pages (inherited from
     * /Pages, or one object referenced by several pages). Here /Im1, a photo that was only drawn
     * on the page that got redacted, is still listed in the resources of every kept page, of a
     * Form XObject and of an annotation appearance. Its bytes must not reach the output.
     */
    @Test fun imagesOnlyDrawnOnARedactedPageDoNotLeakThroughSharedResources() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            val shared = COSDictionary()
            val xobjects = COSDictionary()
            shared.setItem(COSName.XOBJECT, xobjects)
            xobjects.setItem(COSName.getPDFName("Im0"), grayImage(doc, "PUBLIC-IMAGE-"))
            xobjects.setItem(COSName.getPDFName("Im1"), grayImage(doc, "SECRET-PHOTO-"))
            // A form that uses the same shared dictionary as its own resources.
            xobjects.setItem(COSName.getPDFName("Fx"), form(doc, "/Im0 Do", shared))

            // Page 1 (kept) inherits the shared resources from /Pages.
            val p1 = PDPage()
            p1.cosObject.setItem(COSName.CONTENTS, contentStream(doc, "q 10 0 0 10 0 0 cm /Im0 Do Q /Fx Do"))
            val appearance = form(doc, "/Im0 Do", shared)
            val square = annot("Square").apply {
                setItem(COSName.AP, COSDictionary().apply { setItem(COSName.N, appearance) })
            }
            p1.cosObject.setItem(COSName.ANNOTS, COSArray().apply { add(square) })
            doc.addPage(p1)
            p1.cosObject.removeItem(COSName.RESOURCES)

            // Page 2 is the redacted page: a single picture with its own resources.
            val p2 = PDPage()
            p2.cosObject.setItem(COSName.CONTENTS, contentStream(doc, "q 612 0 0 792 0 0 cm /Im9 Do Q"))
            p2.cosObject.setItem(COSName.RESOURCES, COSDictionary().apply {
                setItem(COSName.XOBJECT, COSDictionary().apply {
                    setItem(COSName.getPDFName("Im9"), grayImage(doc, "REDACTED-PICTURE-"))
                })
            })
            doc.addPage(p2)

            // Page 3 (kept) references the same dictionary directly.
            val p3 = PDPage()
            p3.cosObject.setItem(COSName.CONTENTS, contentStream(doc, "/Im0 Do"))
            doc.addPage(p3)
            p3.cosObject.setItem(COSName.RESOURCES, shared)

            doc.pages.cosObject.setItem(COSName.RESOURCES, shared)
            doc.save(input)
        }
        assertTrue(deepText(input).contains("SECRET-PHOTO-"))

        val out = finish(input)

        val after = deepText(out)
        assertFalse("redacted photo leaked", after.contains("SECRET-PHOTO-"))
        // Positive controls: what the kept pages and the redacted page draw is all still there.
        assertTrue(after.contains("PUBLIC-IMAGE-"))
        assertTrue(after.contains("REDACTED-PICTURE-"))
        PDDocument.load(out).use { doc ->
            assertEquals(3, doc.numberOfPages)
            fun xobjectNames(res: COSDictionary?) =
                (res?.getDictionaryObject(COSName.XOBJECT) as? COSDictionary)?.keySet()?.map { it.name }?.toSet()
            val p1 = doc.getPage(0)
            assertEquals(setOf("Im0", "Fx"), xobjectNames(p1.resources.cosObject))
            val fx = (p1.resources.cosObject.getDictionaryObject(COSName.XOBJECT) as COSDictionary)
                .getDictionaryObject(COSName.getPDFName("Fx")) as COSStream
            assertEquals(setOf("Im0"), xobjectNames(fx.getDictionaryObject(COSName.RESOURCES) as COSDictionary))
            assertEquals(setOf("Im9"), xobjectNames(doc.getPage(1).resources.cosObject))
            assertEquals(setOf("Im0"), xobjectNames(doc.getPage(2).resources.cosObject))
            assertNull(doc.pages.cosObject.getDictionaryObject(COSName.RESOURCES))
        }
    }

    /** PDFium copies /Prev and /First onto the imported page dictionary itself, too. */
    @Test fun stalePrevAndFirstOnThePageItselfAreDropped() {
        val input = tmp.newFile()
        PDDocument().use { doc ->
            val page = pageWithText(doc, "PUBLIC-0")
            page.cosObject.setItem(COSName.getPDFName("Prev"), flateStream(doc, "SECRET-PAGE-PREV"))
            page.cosObject.setItem(COSName.getPDFName("First"), flateStream(doc, "SECRET-PAGE-FIRST"))
            doc.save(input)
        }
        assertTrue(deepText(input).contains("SECRET-PAGE-PREV"))

        val out = finish(input)

        val after = deepText(out)
        assertFalse(after.contains("SECRET-PAGE-PREV"))
        assertFalse(after.contains("SECRET-PAGE-FIRST"))
        assertTrue(after.contains("PUBLIC-0"))
    }
}
