package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ToolCacheCleanerTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun File.aged(at: Long) = apply { setLastModified(at) }

    @Test
    fun leftoversFromAnEarlierRunAreDeletedAndThisRunsFilesKept() {
        val cache = tmp.newFolder("cache")
        val started = 1_800_000_000_000L
        val old = started - 60_000
        val oldStaged = File(cache, "tool-in/old.pdf").apply { parentFile!!.mkdirs(); writeText("x") }.aged(old)
        val newStaged = File(cache, "tool-in/new.pdf").apply { writeText("x") }.aged(started + 1_000)
        val oldRunDir = File(cache, "tool-tmp/run-1").apply { mkdirs() }
        File(oldRunDir, "partial.pdf").apply { writeText("x") }.aged(old)
        oldRunDir.aged(old)
        val unrelated = File(cache, "thumbnails/t.png").apply { parentFile!!.mkdirs(); writeText("x") }.aged(old)

        val deleted = ToolCacheCleaner.clean(cache, startedAt = started)

        assertEquals(2, deleted)
        assertFalse(oldStaged.exists())
        assertFalse(oldRunDir.exists())
        assertTrue(newStaged.exists())
        assertTrue(unrelated.exists())
    }

    @Test
    fun missingFoldersAreFine() {
        assertEquals(0, ToolCacheCleaner.clean(tmp.newFolder("empty"), startedAt = 0L))
    }
}
