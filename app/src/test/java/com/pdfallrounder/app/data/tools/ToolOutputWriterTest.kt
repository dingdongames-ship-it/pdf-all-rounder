package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class ToolOutputWriterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun targetUsesSuffixAndPdfExtension() {
        val dir = tmp.newFolder()
        assertEquals(File(dir, "Contract (redacted).pdf"), ToolOutputWriter.targetFor(dir, "Contract.pdf", "redacted"))
    }

    @Test
    fun targetDeduplicates() {
        val dir = tmp.newFolder()
        File(dir, "Contract (redacted).pdf").writeText("x")
        assertEquals(File(dir, "Contract (redacted) (2).pdf"), ToolOutputWriter.targetFor(dir, "Contract.pdf", "redacted"))
        File(dir, "Contract (redacted) (2).pdf").writeText("x")
        assertEquals(File(dir, "Contract (redacted) (3).pdf"), ToolOutputWriter.targetFor(dir, "Contract.pdf", "redacted"))
    }

    @Test
    fun targetForPart() {
        val dir = tmp.newFolder()
        assertEquals(
            File(dir, "Big (part 2 of 5).pdf"),
            ToolOutputWriter.targetFor(dir, "Big.pdf", "split", part = 2, partsTotal = 5),
        )
    }

    @Test
    fun writeAtomicallyRenamesTempOnSuccess() {
        val dir = tmp.newFolder()
        val target = File(dir, "out.pdf")
        ToolOutputWriter.writeAtomically(target) { it.writeText("abc") }
        assertEquals("abc", target.readText())
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test
    fun writeAtomicallyReplacesExistingTarget() {
        val dir = tmp.newFolder()
        val target = File(dir, "out.pdf").apply { writeText("old") }
        ToolOutputWriter.writeAtomically(target) { it.writeText("new") }
        assertEquals("new", target.readText())
    }

    @Test
    fun failedWriteRemovesTempAndKeepsTargetAbsent() {
        val dir = tmp.newFolder()
        val target = File(dir, "out.pdf")
        try {
            ToolOutputWriter.writeAtomically(target) {
                it.writeText("partial")
                throw IOException("disk full")
            }
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("disk full", e.message)
        }
        assertFalse(target.exists())
        assertTrue(dir.listFiles()!!.none { it.name.endsWith(".tmp") })
    }
}
