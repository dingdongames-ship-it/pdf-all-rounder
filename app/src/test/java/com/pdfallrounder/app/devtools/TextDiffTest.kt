package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TextDiffTest {
    @Test
    fun replacedLine() {
        assertEquals(
            listOf(
                DiffLine(DiffType.SAME, "a", 1, 1),
                DiffLine(DiffType.REMOVED, "b", 2, null),
                DiffLine(DiffType.ADDED, "x", null, 2),
                DiffLine(DiffType.SAME, "c", 3, 3),
            ),
            TextDiff.diff("a\nb\nc", "a\nx\nc"),
        )
    }

    @Test
    fun identicalIsAllSame() {
        val d = TextDiff.diff("a\nb", "a\nb")
        assertEquals(listOf(DiffType.SAME, DiffType.SAME), d.map { it.type })
    }

    @Test
    fun emptyOldIsAllAdded() {
        val d = TextDiff.diff("", "a\nb")
        assertEquals(listOf(DiffType.ADDED, DiffType.ADDED), d.map { it.type })
        assertEquals(listOf(1, 2), d.map { it.newLine })
    }

    @Test
    fun removedBeforeAddedInBlock() {
        val d = TextDiff.diff("a\nb\nc\nz", "a\nx\ny\nz")
        assertEquals(
            listOf(DiffType.SAME, DiffType.REMOVED, DiffType.REMOVED, DiffType.ADDED, DiffType.ADDED, DiffType.SAME),
            d.map { it.type },
        )
    }

    @Test
    fun completelyDifferentLargeInputsStillDiff() {
        val old = (1..1500).joinToString("\n") { "o$it" }
        val new = (1..1500).joinToString("\n") { "n$it" }
        assertEquals(3000, TextDiff.diff(old, new).size)
    }

    @Test
    fun tooManyLinesThrows() {
        val big = (1..5001).joinToString("\n") { "l$it" }
        val e = assertThrows(DevToolException::class.java) { TextDiff.diff(big, "a") }
        assertEquals(ErrorKind.TOO_LARGE, e.kind)
    }
}
