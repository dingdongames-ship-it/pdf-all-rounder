package com.pdfallrounder.app.data.tools

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FlattenToolTest {

    private val bridge = NativePdfBridge
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File
    private lateinit var outDir: File

    @Before
    fun setUp() {
        bridge.nativeInitLibrary()
        dir = File(context.cacheDir, "flatten-tool-test").apply {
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
    fun flattenWritesNewFileAndKeepsInput() {
        val src = writeAnnotatedPdf("annotated.pdf")
        val before = src.readBytes()

        val result = runTool(src)

        assertArrayEquals(before, src.readBytes())
        assertEquals(1, result.outputs.size)
        val out = result.outputs.single()
        assertTrue(out.exists())
        assertEquals(outDir, out.parentFile)
        assertEquals("annotated (flattened).pdf", out.name)
        assertEquals(1, result.pageCount)

        val doc = bridge.nativeOpenDocument(out.absolutePath)
        assertNotEquals(0L, doc)
        try {
            for (i in 0 until bridge.nativeGetPageCount(doc)) {
                assertEquals(NativePdfBridge.FLATTEN_NOTHINGTODO, bridge.nativeFlattenPage(doc, i))
            }
        } finally {
            bridge.nativeCloseDocument(doc)
        }
    }

    @Test
    fun nothingToFlattenThrowsUserException() {
        val src = buildPlainPdf("plain.pdf")
        try {
            runTool(src)
            fail("expected ToolUserException")
        } catch (e: ToolUserException) {
            assertEquals(R.string.flatten_nothing, e.userMessageRes)
        }
        assertEquals(0, outDir.list()?.size ?: 0)
    }

    private fun runTool(file: File): ToolResult = runBlocking {
        FlattenTool.run(
            StagedInput(file, file.name, null),
            Unit,
            ToolContext(
                tempDir = dir,
                reportProgress = {},
                ensureActive = {},
                outputDir = outDir,
            ),
        )
    }

    /** One image page and no annotations, built with the existing natives. */
    private fun buildPlainPdf(name: String): File {
        val doc = bridge.nativeCreateEmptyDocument()
        assertNotEquals(0L, doc)
        val px = ByteArray(100 * 100 * 4) { 0xFF.toByte() }
        assertTrue(bridge.nativeAddPageFromImage(doc, 100, 100, px))
        val file = File(dir, name)
        assertTrue(bridge.nativeSaveNewDocument(doc, file.absolutePath))
        return file
    }

    /** Hand-written PDF with one printable Square annotation (same fixture as NewNativeCallsTest). */
    private fun writeAnnotatedPdf(name: String): File {
        val appearance = "0 0 1 rg 0 0 100 100 re f"
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << >> /Annots [4 0 R] >>",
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

    @Test
    fun flattenPasswordProtectedPdfKeepsItLocked() {
        val src = encrypt(writeAnnotatedPdf("annotated.pdf"), "s3cret")

        val result = runBlocking {
            FlattenTool.run(
                StagedInput(src, "annotated.pdf", "s3cret"),
                Unit,
                ToolContext(tempDir = dir, reportProgress = {}, ensureActive = {}, outputDir = outDir),
            )
        }

        val out = result.outputs.single()
        assertEquals("annotated (flattened).pdf", out.name)
        assertLockedWith(out, "s3cret")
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
