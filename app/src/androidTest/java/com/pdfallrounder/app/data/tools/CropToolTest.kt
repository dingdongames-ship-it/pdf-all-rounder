package com.pdfallrounder.app.data.tools

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CropToolTest {

    private val bridge = NativePdfBridge
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File
    private lateinit var outDir: File

    @Before
    fun setUp() {
        bridge.nativeInitLibrary()
        dir = File(context.cacheDir, "crop-tool-test").apply {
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
    fun cropAllPagesSetsBox() {
        val src = writePdf("two.pdf", listOf(PageSpec(), PageSpec()))
        val before = src.readBytes()

        val result = runTool(src, CropOptions(ViewBox(0.1f, 0.1f, 0.9f, 0.9f), PageSelection.All))

        assertArrayEquals(before, src.readBytes())
        val out = result.outputs.single()
        assertEquals("two (cropped).pdf", out.name)
        assertEquals(listOf("480x640", "480x640"), displayedSizes(out))
        assertBox(floatArrayOf(60f, 80f, 540f, 720f), visibleBox(out, 0))
        assertEquals(1, outDir.list()!!.size) // no tmp file left behind
    }

    @Test
    fun cropOnlySelectedPage() {
        val src = writePdf("two.pdf", listOf(PageSpec(), PageSpec()))

        val result = runTool(src, CropOptions(ViewBox(0.1f, 0.1f, 0.9f, 0.9f), PageSelection.Only(setOf(1))))

        assertEquals(listOf("600x800", "480x640"), displayedSizes(result.outputs.single()))
    }

    @Test
    fun cropRespectsRotation() {
        // 600x800 with /Rotate 90 is shown 800 wide x 600 tall.
        val src = writePdf("rot.pdf", listOf(PageSpec(rotate = 90)))
        assertEquals(listOf("800x600"), displayedSizes(src))

        // Left half, top three quarters of the page as shown.
        val result = runTool(src, CropOptions(ViewBox(0f, 0f, 0.5f, 0.75f), PageSelection.All))

        val out = result.outputs.single()
        assertEquals(listOf("400x450"), displayedSizes(out))
        // Shown top-left is unrotated bottom-left for /Rotate 90.
        assertBox(floatArrayOf(0f, 0f, 450f, 400f), visibleBox(out, 0))
    }

    @Test
    fun cropOffsetsNonZeroOriginMediaBox() {
        val src = writePdf("origin.pdf", listOf(PageSpec(mediaBox = "100 50 700 850")))

        val result = runTool(src, CropOptions(ViewBox(0.1f, 0.1f, 0.9f, 0.9f), PageSelection.All))

        val out = result.outputs.single()
        assertEquals(listOf("480x640"), displayedSizes(out))
        assertBox(floatArrayOf(160f, 130f, 640f, 770f), visibleBox(out, 0))
    }

    private fun runTool(file: File, options: CropOptions): ToolResult = runBlocking {
        CropTool.run(
            StagedInput(file, file.name, null),
            options,
            ToolContext(tempDir = dir, reportProgress = {}, ensureActive = {}, outputDir = outDir),
        )
    }

    private fun displayedSizes(file: File): List<String> {
        val doc = bridge.nativeOpenDocument(file.absolutePath)
        assertNotEquals(0L, doc)
        try {
            return (0 until bridge.nativeGetPageCount(doc)).map { i ->
                val page = bridge.nativeLoadPage(doc, i)
                assertNotEquals(0L, page)
                try {
                    val packed = bridge.nativeGetPageSize(page)
                    "${(packed shr 32).toInt()}x${(packed and 0xFFFF_FFFFL).toInt()}"
                } finally {
                    bridge.nativeClosePage(page)
                }
            }
        } finally {
            bridge.nativeCloseDocument(doc)
        }
    }

    private fun visibleBox(file: File, index: Int): FloatArray {
        val doc = bridge.nativeOpenDocument(file.absolutePath)
        assertNotEquals(0L, doc)
        try {
            val box = bridge.nativeGetPageBoundingBox(doc, index)
            assertNotNull(box)
            return box!!
        } finally {
            bridge.nativeCloseDocument(doc)
        }
    }

    private fun assertBox(expected: FloatArray, actual: FloatArray) {
        assertArrayEquals(expected, actual, 0.5f)
    }

    private data class PageSpec(val mediaBox: String = "0 0 600 800", val rotate: Int = 0)

    /** Hand-written PDF; each page draws a grey square so it isn't blank. */
    private fun writePdf(name: String, pages: List<PageSpec>): File {
        val content = "0.5 g 150 200 100 100 re f"
        val objects = mutableListOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [${pages.indices.joinToString(" ") { "${3 + 2 * it} 0 R" }}] /Count ${pages.size} >>",
        )
        pages.forEachIndexed { i, p ->
            val contentsObj = 4 + 2 * i
            objects += "<< /Type /Page /Parent 2 0 R /MediaBox [${p.mediaBox}] /Rotate ${p.rotate} " +
                "/Resources << >> /Contents $contentsObj 0 R >>"
            objects += "<< /Length ${content.length} >>\nstream\n$content\nendstream"
        }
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

    @Test
    fun cropPasswordProtectedPdfKeepsItLocked() {
        val src = encrypt(writePdf("two.pdf", listOf(PageSpec(), PageSpec())), "s3cret")

        val result = runBlocking {
            CropTool.run(
                StagedInput(src, "two.pdf", "s3cret"),
                CropOptions(ViewBox(0.1f, 0.1f, 0.9f, 0.9f), PageSelection.All),
                ToolContext(tempDir = dir, reportProgress = {}, ensureActive = {}, outputDir = outDir),
            )
        }

        val out = result.outputs.single()
        assertEquals("two (cropped).pdf", out.name)
        assertLockedWith(out, "s3cret")
        assertEquals(1, outDir.list()!!.size) // no tmp file left behind
    }

    /** Locks [file] in place with AES-128 and user password [password], built with pdfbox. */
    private fun encrypt(file: File, password: String): File {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
        val locked = File(file.parentFile, "locked-" + file.name)
        com.tom_roush.pdfbox.pdmodel.PDDocument.load(file).use { doc ->
            doc.protect(
                com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy(
                    password, password, com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission(),
                ).apply { encryptionKeyLength = 128 },
            )
            doc.save(locked)
        }
        return locked
    }

    /** [file] opens only with [password]. */
    private fun assertLockedWith(file: File, password: String) {
        assertEquals(0L, bridge.nativeOpenDocument(file.absolutePath))
        assertEquals(NativePdfBridge.ERR_PASSWORD, bridge.nativeGetLastError())
        val doc = bridge.nativeOpenDocWithPassword(file.absolutePath, password)
        assertNotEquals(0L, doc)
        bridge.nativeCloseDocument(doc)
    }
}
