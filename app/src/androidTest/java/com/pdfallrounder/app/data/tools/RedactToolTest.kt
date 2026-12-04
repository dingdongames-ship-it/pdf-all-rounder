package com.pdfallrounder.app.data.tools

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import com.pdfallrounder.app.presentation.ui.reader.PDFRenderer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RedactToolTest {

    private val bridge = NativePdfBridge
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File
    private lateinit var outDir: File

    /** Covers "SECRET-n" (72..~210 x 700..724 pt on a 612x792 page). */
    private val secretBox = ViewBox(0.05f, 0.05f, 0.6f, 0.15f)

    @Before
    fun setUp() {
        bridge.nativeInitLibrary()
        PDFBoxResourceLoader.init(context)
        dir = File(context.cacheDir, "redact-tool-test").apply {
            deleteRecursively()
            mkdirs()
        }
        outDir = File(dir, "out").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun textInsideBoxIsGone() {
        val src = RedactFixtures.threePages(dir)
        val out = runTool(src, mapOf(1 to listOf(secretBox))).outputs.single()

        val text = pageTexts(out)
        assertFalse(text[1].contains("SECRET-1"))
        assertFalse(text[1].contains("PUBLIC-1"))
        assertTrue(text[0].contains("SECRET-0") && text[0].contains("PUBLIC-0"))
        assertTrue(text[2].contains("SECRET-2") && text[2].contains("PUBLIC-2"))
        // Nothing of page 1 survives anywhere in the file, not even as an unreferenced object.
        val raw = searchableText(out)
        assertTrue(raw.contains("SECRET-0")) // positive control: the search does see (compressed) page text
        assertFalse(raw.contains("SECRET-1"))
        assertFalse(raw.contains("PUBLIC-1"))
        assertFalse(raw.contains("ANNOT-SECRET-1"))
        // The box is painted black; the rest of the page is still there as a picture.
        val bmp = render(out, 1)
        try {
            assertTrue(meanLuma(bmp, secretBox) < 10)
            assertTrue(meanLuma(bmp, ViewBox(0.1f, 0.85f, 0.4f, 0.88f)) < 250) // PUBLIC-1 still visible
            assertTrue(meanLuma(bmp, RedactFixtures.ANNOT_VIEW) < 250) // the comment is burnt in
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun redactedPageIsSingleImage() {
        val src = RedactFixtures.threePages(dir)
        val out = runTool(src, mapOf(1 to listOf(secretBox))).outputs.single()

        val doc = open(out)
        try {
            assertEquals(1, bridge.nativeExtractPageImages(doc, 1)?.size ?: 0)
            assertEquals("", pageText(doc, 1).trim())
        } finally {
            bridge.nativeCloseDocument(doc)
        }
    }

    @Test
    fun metadataCleared() {
        val src = RedactFixtures.threePages(dir)
        val out = runTool(src, mapOf(1 to listOf(secretBox))).outputs.single()

        val doc = open(out)
        try {
            bridge.nativeGetMetadata(doc).forEach { assertTrue(it.isNullOrEmpty()) }
        } finally {
            bridge.nativeCloseDocument(doc)
        }
        val raw = searchableText(out)
        assertFalse(raw.contains("Confidential"))
        assertFalse(raw.contains("Agent X"))
    }

    @Test
    fun outlineKept() {
        val src = RedactFixtures.threePages(dir)
        val out = runTool(src, mapOf(1 to listOf(secretBox))).outputs.single()

        val expected = listOf("First" to 0, "Second" to 2)
        assertEquals(expected, readOutline(src, null).map { it.title to it.pageIndex })
        assertEquals(expected, readOutline(out, null).map { it.title to it.pageIndex })
    }

    @Test
    fun rotatedPageRedactsVisibleArea() {
        // 600x800 with /Rotate 90 is shown 800 wide x 600 tall; "SECRET-r" sits at unrotated
        // x 72..~200, y 700..724, i.e. shown at u 0.875..0.905, v 0.12..0.33.
        val src = RedactFixtures.rotated(dir)
        val box = ViewBox(0.85f, 0.08f, 0.95f, 0.4f)
        val out = runTool(src, mapOf(0 to listOf(box))).outputs.single()

        assertEquals("", pageTexts(out)[0].trim())
        assertFalse(searchableText(out).contains("SECRET-r"))
        val doc = open(out)
        try {
            assertEquals(0, bridge.nativeGetPageRotation(doc, 0))
            val page = bridge.nativeLoadPage(doc, 0)
            val packed = bridge.nativeGetPageSize(page)
            bridge.nativeClosePage(page)
            assertEquals("800x600", "${(packed shr 32).toInt()}x${(packed and 0xFFFF_FFFFL).toInt()}")
        } finally {
            bridge.nativeCloseDocument(doc)
        }
        val bmp = render(out, 0)
        try {
            assertTrue(meanLuma(bmp, box) < 10)
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun inputUntouched() {
        val src = RedactFixtures.threePages(dir)
        val before = src.readBytes()
        runTool(src, mapOf(1 to listOf(secretBox)))
        assertArrayEquals(before, src.readBytes())
        assertEquals(1, outDir.list()!!.size) // no tmp file left behind
    }

    @Test
    fun passwordIsCarriedOver() {
        val src = RedactFixtures.threePages(dir)
        PasswordCarrier.reapply(src, "pw")
        val out = runBlocking {
            RedactTool.run(
                StagedInput(src, "locked.pdf", "pw"),
                RedactOptions(mapOf(1 to listOf(secretBox))),
                ToolContext(tempDir = dir, reportProgress = {}, ensureActive = {}, outputDir = outDir),
            )
        }.outputs.single()

        assertEquals(0L, bridge.nativeOpenDocument(out.absolutePath))
        assertEquals(NativePdfBridge.ERR_PASSWORD, bridge.nativeGetLastError())
        val doc = bridge.nativeOpenDocWithPassword(out.absolutePath, "pw")
        assertNotEquals(0L, doc)
        try {
            assertEquals(3, bridge.nativeGetPageCount(doc))
            assertFalse(pageText(doc, 1).contains("SECRET-1"))
            bridge.nativeGetMetadata(doc).forEach { assertTrue(it.isNullOrEmpty()) }
        } finally {
            bridge.nativeCloseDocument(doc)
        }
    }

    @Test
    fun zeroAreaBoxLeavesPageAlone() {
        val src = RedactFixtures.threePages(dir)
        val flat = ViewBox(0.1f, 0.5f, 0.6f, 0.5f)
        val out = runTool(src, mapOf(0 to listOf(flat), 2 to listOf(secretBox))).outputs.single()

        val text = pageTexts(out)
        assertTrue(text[0].contains("SECRET-0"))
        assertFalse(text[2].contains("SECRET-2"))
    }

    private fun runTool(file: File, boxes: Map<Int, List<ViewBox>>): ToolResult = runBlocking {
        RedactTool.run(
            StagedInput(file, file.name, null),
            RedactOptions(boxes),
            ToolContext(tempDir = dir, reportProgress = {}, ensureActive = {}, outputDir = outDir),
        )
    }

    private fun open(file: File): Long {
        val doc = bridge.nativeOpenDocument(file.absolutePath)
        assertNotEquals(0L, doc)
        return doc
    }

    private fun pageText(doc: Long, i: Int): String {
        val tp = bridge.nativeLoadTextPage(doc, i)
        if (tp == 0L) return ""
        try {
            return bridge.nativeGetPageText(tp)
        } finally {
            bridge.nativeCloseTextPage(tp)
        }
    }

    private fun pageTexts(file: File): List<String> {
        val doc = open(file)
        try {
            return (0 until bridge.nativeGetPageCount(doc)).map { pageText(doc, it) }
        } finally {
            bridge.nativeCloseDocument(doc)
        }
    }

    private fun render(file: File, page: Int): Bitmap = runBlocking {
        val r = PDFRenderer()
        try {
            assertTrue(r.open(file.absolutePath).isSuccess)
            r.renderPageAtDpi(page, 72)!!
        } finally {
            r.close()
        }
    }

    /**
     * The file's raw bytes plus every stream inflated. PDFium Flate-compresses imported content
     * streams, so a plain byte search would miss text (and object streams would hide objects).
     */
    private fun searchableText(file: File): String {
        val data = file.readBytes()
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
                val inflater = java.util.zip.Inflater()
                inflater.setInput(data, s, e - s)
                val buf = ByteArray(8192)
                val bo = java.io.ByteArrayOutputStream()
                while (!inflater.finished()) {
                    val k = inflater.inflate(buf)
                    if (k == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                    bo.write(buf, 0, k)
                }
                inflater.end()
                sb.append(' ').append(String(bo.toByteArray(), Charsets.ISO_8859_1))
            } catch (_: java.util.zip.DataFormatException) {
                // Not a Flate stream (e.g. the JPEG); its raw bytes are already in [raw].
            }
            i = e + 9
        }
        return sb.toString()
    }

    /** Average 0..255 brightness of [box] (fractions of the bitmap). */
    private fun meanLuma(bmp: Bitmap, box: ViewBox): Int {
        val l = (box.left * bmp.width).toInt() + 1
        val t = (box.top * bmp.height).toInt() + 1
        val r = (box.right * bmp.width).toInt() - 1
        val b = (box.bottom * bmp.height).toInt() - 1
        var sum = 0L
        var n = 0
        for (y in t until b) for (x in l until r) {
            val p = bmp.getPixel(x, y)
            sum += ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)) / 3
            n++
        }
        return (sum / n).toInt()
    }
}

/** Hand-written PDFs with real text in standard Type1 Helvetica, stored uncompressed. */
internal object RedactFixtures {

    /** Where page 1's FreeText comment appears, as a fraction of the 612x792 page. */
    val ANNOT_VIEW = ViewBox(300f / 612f, (792f - 440f) / 792f, 550f / 612f, (792f - 400f) / 792f)

    private fun text(n: String) =
        "BT /F1 24 Tf 72 700 Td (SECRET-$n) Tj ET BT /F1 24 Tf 72 100 Td (PUBLIC-$n) Tj ET"

    /**
     * 3 pages (612x792) with "SECRET-n" near the top and "PUBLIC-n" near the bottom; page 0 links
     * to page 1; page 1 has a FreeText comment "ANNOT-SECRET-1"; Info Title "Confidential",
     * Author "Agent X", an XMP stream, and bookmarks "First" (page 0) and "Second" (page 2).
     */
    fun threePages(dir: File): File {
        // 1 catalog, 2 pages, 3 font, 4 info, 5 xmp, 6 outlines, 7-8 items,
        // pages 9/11/13 with contents 10/12/14, 15 link annot, 16 freetext, 17 its appearance
        val xmp = "<?xpacket begin=''?><x:xmpmeta xmlns:x='adobe:ns:meta/'><dc:title>Confidential</dc:title></x:xmpmeta><?xpacket end='w'?>"
        val ap = "BT /F1 14 Tf 5 15 Td (ANNOT-SECRET-1) Tj ET"
        val objs = listOf(
            "<< /Type /Catalog /Pages 2 0 R /Outlines 6 0 R /Metadata 5 0 R >>",
            "<< /Type /Pages /Kids [9 0 R 11 0 R 13 0 R] /Count 3 >>",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            "<< /Title (Confidential) /Author (Agent X) /Producer (Fixture) >>",
            "<< /Type /Metadata /Subtype /XML /Length ${xmp.length} >>\nstream\n$xmp\nendstream",
            "<< /Type /Outlines /First 7 0 R /Last 8 0 R /Count 2 >>",
            "<< /Title (First) /Parent 6 0 R /Next 8 0 R /Dest [9 0 R /Fit] >>",
            "<< /Title (Second) /Parent 6 0 R /Prev 7 0 R /Dest [13 0 R /Fit] >>",
            page(10, "/Annots [15 0 R]"),
            stream(text("0")),
            page(12, "/Annots [16 0 R]"),
            stream(text("1")),
            page(14, ""),
            stream(text("2")),
            "<< /Type /Annot /Subtype /Link /Rect [72 650 200 680] /Border [0 0 0] /Dest [11 0 R /Fit] >>",
            "<< /Type /Annot /Subtype /FreeText /Rect [300 400 550 440] /F 4 /Contents (ANNOT-SECRET-1) " +
                "/DA (/F1 14 Tf 0 g) /P 11 0 R /AP << /N 17 0 R >> >>",
            "<< /Type /XObject /Subtype /Form /BBox [0 0 250 40] /Resources << /Font << /F1 3 0 R >> >> " +
                "/Length ${ap.length} >>\nstream\n$ap\nendstream",
        )
        return write(File(dir, "secret.pdf"), objs, "/Info 4 0 R")
    }

    /** One 600x800 page with /Rotate 90 and "SECRET-r" / "PUBLIC-r". */
    fun rotated(dir: File): File {
        val objs = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [4 0 R] /Count 1 >>",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 600 800] /Rotate 90 " +
                "/Resources << /Font << /F1 3 0 R >> >> /Contents 5 0 R >>",
            stream(text("r")),
        )
        return write(File(dir, "rotated.pdf"), objs, "")
    }

    private fun page(contents: Int, extra: String) =
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R >> >> " +
            "/Contents $contents 0 R $extra >>"

    private fun stream(s: String) = "<< /Length ${s.length} >>\nstream\n$s\nendstream"

    private fun write(file: File, objs: List<String>, trailerExtra: String): File {
        val sb = StringBuilder("%PDF-1.7\n")
        val offsets = ArrayList<Int>()
        objs.forEachIndexed { i, body ->
            offsets += sb.length
            sb.append("${i + 1} 0 obj\n").append(body).append("\nendobj\n")
        }
        val xref = sb.length
        sb.append("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { sb.append(String.format("%010d 00000 n \n", it)) }
        sb.append("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R $trailerExtra >>\nstartxref\n$xref\n%%EOF\n")
        file.writeBytes(sb.toString().toByteArray(Charsets.ISO_8859_1))
        return file
    }
}
