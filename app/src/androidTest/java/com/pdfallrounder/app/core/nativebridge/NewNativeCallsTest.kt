package com.pdfallrounder.app.core.nativebridge

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device tests for the Wave 1 JNI calls: flatten, crop box, JPEG page insert,
 * page rotation and page subset. Fixtures are built in the test with the existing
 * native calls (or, where no native call can produce the needed structure, a small
 * hand-written PDF) and saved to the app's cache dir.
 */
@RunWith(AndroidJUnit4::class)
class NewNativeCallsTest {

    private val bridge = NativePdfBridge
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File
    private val openDocs = mutableListOf<Long>()

    @Before
    fun setUp() {
        bridge.nativeInitLibrary()
        dir = File(context.cacheDir, "new-native-calls-test").apply {
            deleteRecursively()
            mkdirs()
        }
    }

    @After
    fun tearDown() {
        openDocs.forEach { bridge.nativeCloseDocument(it) }
        openDocs.clear()
        dir.deleteRecursively()
    }

    // ── Flatten ──

    @Test
    fun flattenRemovesAnnotations() {
        // No existing native call creates a real annotation (nativeInsertHighlight adds a
        // filled path object, which FPDFPage_Flatten treats as nothing to do), so the
        // fixture is a hand-written PDF with one printable Square annotation.
        val src = writeAnnotatedPdf("annotated.pdf")
        val doc = open(src)
        assertEquals(NativePdfBridge.FLATTEN_SUCCESS, bridge.nativeFlattenPage(doc, 0))

        val out = File(dir, "flattened.pdf")
        assertTrue(bridge.nativeSaveCopy(doc, out.absolutePath))

        val reopened = open(out)
        assertEquals(NativePdfBridge.FLATTEN_NOTHINGTODO, bridge.nativeFlattenPage(reopened, 0))
    }

    @Test
    fun flattenFailsOnBadPageIndex() {
        val doc = open(buildImageDoc("one.pdf", pages = 1))
        assertEquals(NativePdfBridge.FLATTEN_FAIL, bridge.nativeFlattenPage(doc, 5))
    }

    // ── Crop box ──

    @Test
    fun setCropBoxIsPersisted() {
        val doc = open(buildImageDoc("crop-src.pdf", pages = 1, sizePx = 612 to 792))
        assertTrue(bridge.nativeSetCropBox(doc, 0, 50f, 60f, 300f, 400f))

        val out = File(dir, "cropped.pdf")
        assertTrue(bridge.nativeSaveCopy(doc, out.absolutePath))

        val reopened = open(out)
        // nativeGetPageDimensions is declared in Kotlin but has no C++ implementation, so
        // the size is read through nativeLoadPage + nativeGetPageSize (packed int w/h).
        assertEquals(250 to 340, pageSize(reopened, 0))
    }

    @Test
    fun setCropBoxRejectsEmptyRect() {
        val doc = open(buildImageDoc("crop-bad.pdf", pages = 1))
        assertFalse(bridge.nativeSetCropBox(doc, 0, 300f, 60f, 50f, 400f))
    }

    // ── JPEG page insert ──

    @Test
    fun insertJpegPageAtIndex() {
        val doc = open(buildImageDoc("three.pdf", pages = 3))
        assertTrue(bridge.nativeInsertJpegPage(doc, 1, 612f, 792f, jpegBytes()))

        assertEquals(4, bridge.nativeGetPageCount(doc))
        assertEquals(612 to 792, pageSize(doc, 1))
        assertEquals(100 to 100, pageSize(doc, 0))
        assertEquals(100 to 100, pageSize(doc, 2))
        assertEquals("", pageText(doc, 1))

        // The inserted page survives a save + reopen with its image intact.
        val out = File(dir, "with-jpeg.pdf")
        assertTrue(bridge.nativeSaveCopy(doc, out.absolutePath))
        val reopened = open(out)
        assertEquals(4, bridge.nativeGetPageCount(reopened))
        assertEquals(612 to 792, pageSize(reopened, 1))
        val images = bridge.nativeExtractPageImages(reopened, 1)
        assertEquals(1, images.size)
    }

    @Test
    fun insertJpegPageRejectsInvalidJpegAndLeavesDocUnchanged() {
        val doc = open(buildImageDoc("three-bad.pdf", pages = 3))
        val notJpeg = ByteArray(64) { it.toByte() }
        assertFalse(bridge.nativeInsertJpegPage(doc, 1, 612f, 792f, notJpeg))
        assertFalse(bridge.nativeInsertJpegPage(doc, 1, 612f, 792f, ByteArray(0)))
        // Starts like a JPEG (SOI + marker) but the header cannot be parsed.
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) +
            ByteArray(60)
        assertFalse(bridge.nativeInsertJpegPage(doc, 1, 612f, 792f, fakeJpeg))
        assertEquals(3, bridge.nativeGetPageCount(doc))
    }

    @Test
    fun insertJpegPageRejectsOutOfRangeIndex() {
        val doc = open(buildImageDoc("three-range.pdf", pages = 3))
        assertFalse(bridge.nativeInsertJpegPage(doc, 4, 612f, 792f, jpegBytes()))
        assertFalse(bridge.nativeInsertJpegPage(doc, -1, 612f, 792f, jpegBytes()))
        assertEquals(3, bridge.nativeGetPageCount(doc))
        // Appending at index == page count is allowed.
        assertTrue(bridge.nativeInsertJpegPage(doc, 3, 612f, 792f, jpegBytes()))
        assertEquals(4, bridge.nativeGetPageCount(doc))
    }

    // ── Page rotation ──

    @Test
    fun getPageRotationReadsRotateKey() {
        val rotated = open(writeAnnotatedPdf("rotated.pdf"))
        assertEquals(90, bridge.nativeGetPageRotation(rotated, 0))

        val plain = open(buildImageDoc("plain.pdf", pages = 1))
        assertEquals(0, bridge.nativeGetPageRotation(plain, 0))
        assertEquals(-1, bridge.nativeGetPageRotation(plain, 3))
    }

    // ── Page subset ──

    @Test
    fun newDocumentFromPagesCopiesOnlyChosen() {
        val src = open(buildImageDoc("five.pdf", pages = 5, distinctSizes = true))
        val subset = bridge.nativeNewDocumentFromPages(src, intArrayOf(0, 2, 4))
        assertNotEquals(0L, subset)
        openDocs += subset

        assertEquals(3, bridge.nativeGetPageCount(subset))
        assertEquals(100 to 100, pageSize(subset, 0))
        assertEquals(120 to 100, pageSize(subset, 1))
        assertEquals(140 to 100, pageSize(subset, 2))
        assertEquals(5, bridge.nativeGetPageCount(src))
    }

    @Test
    fun newDocumentFromPagesRejectsEmptyOrOutOfRange() {
        val src = open(buildImageDoc("five-bad.pdf", pages = 5))
        assertEquals(0L, bridge.nativeNewDocumentFromPages(src, intArrayOf()))
        assertEquals(0L, bridge.nativeNewDocumentFromPages(src, intArrayOf(0, 5)))
        assertEquals(0L, bridge.nativeNewDocumentFromPages(src, intArrayOf(-1)))
    }

    // ── Helpers ──

    private fun open(file: File): Long {
        val handle = bridge.nativeOpenDocument(file.absolutePath)
        assertNotEquals("failed to open ${file.name}", 0L, handle)
        openDocs += handle
        return handle
    }

    /**
     * Builds a PDF of [pages] image pages. Page size in points equals the pixel size.
     * With [distinctSizes], page i is (sizePx.first + 10*i) wide so pages can be told apart.
     */
    private fun buildImageDoc(
        name: String,
        pages: Int,
        sizePx: Pair<Int, Int> = 100 to 100,
        distinctSizes: Boolean = false,
    ): File {
        val doc = bridge.nativeCreateEmptyDocument()
        assertNotEquals(0L, doc)
        for (i in 0 until pages) {
            val w = sizePx.first + if (distinctSizes) 10 * i else 0
            val h = sizePx.second
            val pixels = ByteArray(w * h * 4) { 0xFF.toByte() }
            assertTrue(bridge.nativeAddPageFromImage(doc, w, h, pixels))
        }
        val file = File(dir, name)
        // nativeSaveNewDocument closes the handle.
        assertTrue(bridge.nativeSaveNewDocument(doc, file.absolutePath))
        return file
    }

    private fun pageSize(doc: Long, index: Int): Pair<Int, Int> {
        val page = bridge.nativeLoadPage(doc, index)
        assertNotEquals(0L, page)
        try {
            val packed = bridge.nativeGetPageSize(page)
            return (packed ushr 32).toInt() to (packed and 0xFFFF_FFFFL).toInt()
        } finally {
            bridge.nativeClosePage(page)
        }
    }

    private fun pageText(doc: Long, index: Int): String {
        val textPage = bridge.nativeLoadTextPage(doc, index)
        assertNotEquals(0L, textPage)
        try {
            return bridge.nativeGetPageText(textPage)
        } finally {
            bridge.nativeCloseTextPage(textPage)
        }
    }

    private fun jpegBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(64, 80, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(200, 30, 30))
        val out = ByteArrayOutputStream()
        assertTrue(bmp.compress(Bitmap.CompressFormat.JPEG, 90, out))
        bmp.recycle()
        return out.toByteArray()
    }

    /**
     * Writes a one-page 612x792 PDF with /Rotate 90 and one printable Square
     * annotation that has a normal appearance stream.
     */
    private fun writeAnnotatedPdf(name: String): File {
        val appearance = "0 0 1 rg 0 0 100 100 re f"
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Rotate 90 " +
                "/Resources << >> /Annots [4 0 R] >>",
            "<< /Type /Annot /Subtype /Square /Rect [100 100 200 200] /F 4 " +
                "/C [0 0 1] /AP << /N 5 0 R >> >>",
            "<< /Type /XObject /Subtype /Form /BBox [0 0 100 100] " +
                "/Length ${appearance.length} >>\nstream\n$appearance\nendstream",
        )
        val sb = StringBuilder("%PDF-1.7\n")
        val offsets = mutableListOf<Int>()
        objects.forEachIndexed { i, body ->
            offsets += sb.length
            sb.append("${i + 1} 0 obj\n").append(body).append("\nendobj\n")
        }
        val xrefStart = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        offsets.forEach { sb.append(String.format("%010d 00000 n \n", it)) }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\n")
        sb.append("startxref\n$xrefStart\n%%EOF\n")
        val file = File(dir, name)
        file.writeBytes(sb.toString().toByteArray(Charsets.US_ASCII))
        return file
    }
}
