package com.pdfallrounder.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessNamesTest {
    private val pkg = "com.pdfallrounder.app"

    @Test
    fun api28UsesFrameworkName() {
        val name = ProcessNames.resolve(28, { "$pkg:regex" }, { error("unused") }, { error("unused") })
        assertEquals("$pkg:regex", name)
    }

    @Test
    fun api27SkipsFrameworkAndReadsCmdline() {
        val name = ProcessNames.resolve(27, { error("API 28 only") }, { "$pkg:regex" }, { error("unused") })
        assertEquals("$pkg:regex", name)
    }

    @Test
    fun api24FallsBackToActivityManagerWhenCmdlineFails() {
        val name = ProcessNames.resolve(24, { error("API 28 only") }, { throw java.io.IOException() }, { pkg })
        assertEquals(pkg, name)
    }

    @Test
    fun emptyAnswersFallThrough() {
        assertEquals(pkg, ProcessNames.resolve(30, { "" }, { null }, { pkg }))
    }

    @Test
    fun allSourcesFailingGivesNull() {
        assertNull(ProcessNames.resolve(30, { null }, { throw SecurityException() }, { null }))
    }

    @Test
    fun parsesNulTerminatedCmdline() {
        assertEquals("$pkg:regex", ProcessNames.parseCmdline("$pkg:regex\u0000\u0000"))
        assertNull(ProcessNames.parseCmdline("\u0000"))
        assertNull(ProcessNames.parseCmdline(""))
    }

    @Test
    fun mainProcessDetection() {
        assertTrue(ProcessNames.isMain(pkg, pkg))
        assertFalse(ProcessNames.isMain("$pkg:regex", pkg))
        assertTrue("unknown name must not skip start-up", ProcessNames.isMain(null, pkg))
    }
}
