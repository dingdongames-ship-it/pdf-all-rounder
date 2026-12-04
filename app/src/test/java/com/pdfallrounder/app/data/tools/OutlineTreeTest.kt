package com.pdfallrounder.app.data.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class OutlineTreeTest {

    private fun e(id: Long, title: String, page: Int = 0, depth: Int = 0) = OutlineEntry(id, title, page, depth)

    private fun titles(l: List<OutlineEntry>) = l.map { it.title }
    private fun depths(l: List<OutlineEntry>) = l.map { it.depth }

    @Test fun fromNativeParsesTriples() {
        val list = OutlineTree.fromNative(arrayOf("Intro", "0", "0", "Detail", "4", "1", "Part", "5", "0"))
        assertEquals(listOf("Intro", "Detail", "Part"), titles(list))
        assertEquals(listOf(0, 4, 5), list.map { it.pageIndex })
        assertEquals(listOf(0, 1, 0), depths(list))
        assertEquals(listOf(1L, 2L, 3L), list.map { it.id })
    }

    @Test fun addAfterInsertsAtSameDepth() {
        val list = listOf(e(1, "A"), e(2, "A1", depth = 1), e(3, "B"))
        // After A: lands after A's whole block (A1), at A's depth.
        val r = OutlineTree.add(list, 1, "New", 7)
        assertEquals(listOf("A", "A1", "New", "B"), titles(r))
        assertEquals(listOf(0, 1, 0, 0), depths(r))
        assertEquals(7, r[2].pageIndex)
        assertEquals(4L, r[2].id)
        // After the child: same depth as the child.
        val r2 = OutlineTree.add(list, 2, "Kid", 1)
        assertEquals(listOf("A", "A1", "Kid", "B"), titles(r2))
        assertEquals(listOf(0, 1, 1, 0), depths(r2))
        // Null appends at depth 0.
        val r3 = OutlineTree.add(list, null, "End", 2)
        assertEquals("End", r3.last().title)
        assertEquals(0, r3.last().depth)
    }

    @Test fun indentRequiresPreviousSibling() {
        val list = listOf(e(1, "A"), e(2, "B"))
        assertEquals(list, OutlineTree.indent(list, 1))
        val r = OutlineTree.indent(list, 2)
        assertEquals(listOf(0, 1), depths(r))
    }

    @Test fun moveUpCarriesChildren() {
        val list = listOf(e(1, "A"), e(2, "A1", depth = 1), e(3, "B"))
        val r = OutlineTree.moveUp(list, 3)
        assertEquals(listOf("B", "A", "A1"), titles(r))
        assertEquals(listOf(0, 0, 1), depths(r))
        assertEquals(list, OutlineTree.moveUp(list, 1))
    }

    @Test fun moveDownCarriesChildren() {
        val list = listOf(e(1, "A"), e(2, "A1", depth = 1), e(3, "B"))
        val r = OutlineTree.moveDown(list, 1)
        assertEquals(listOf("B", "A", "A1"), titles(r))
        assertEquals(list, OutlineTree.moveDown(list, 3))
    }

    @Test fun outdentStopsAtZero() {
        val list = listOf(e(1, "A"), e(2, "A1", depth = 1), e(3, "A11", depth = 2))
        assertEquals(list.take(1), OutlineTree.outdent(list.take(1), 1))
        val r = OutlineTree.outdent(list, 2)
        assertEquals(listOf(0, 0, 1), depths(r))
    }

    @Test fun deleteRemovesChildren() {
        val list = listOf(e(1, "A"), e(2, "A1", depth = 1), e(3, "B"))
        assertEquals(listOf("B"), titles(OutlineTree.delete(list, 1)))
        assertEquals(list, OutlineTree.delete(list, 99))
    }

    // A(1) { A1(2), A2(3) }, B(4)
    private val nested = listOf(e(1, "A"), e(2, "A1", depth = 1), e(3, "A2", depth = 1), e(4, "B"))

    @Test fun moveAmongNestedSiblings() {
        val up = OutlineTree.moveUp(nested, 3)
        assertEquals(listOf("A", "A2", "A1", "B"), titles(up))
        assertEquals(listOf(0, 1, 1, 0), depths(up))
        assertEquals(nested, OutlineTree.moveUp(nested, 2))
        val down = OutlineTree.moveDown(nested, 2)
        assertEquals(listOf("A", "A2", "A1", "B"), titles(down))
        assertEquals(nested, OutlineTree.moveDown(nested, 3))
    }

    @Test fun addAfterNestedChild() {
        val r = OutlineTree.add(nested, 2L, "New", 5)
        assertEquals(listOf("A", "A1", "New", "A2", "B"), titles(r))
        assertEquals(listOf(0, 1, 1, 1, 0), depths(r))
    }

    @Test fun indentAndOutdentCarryChildren() {
        // B has a previous sibling A, so B (with its child) moves under A.
        val list = listOf(e(1, "A"), e(2, "B"), e(3, "B1", depth = 1))
        val r = OutlineTree.indent(list, 2)
        assertEquals(listOf(0, 1, 2), depths(r))
        assertEquals(list, OutlineTree.outdent(r, 2))
        // Indenting a nested entry with no previous sibling is refused.
        assertEquals(r, OutlineTree.indent(r, 3))
    }

    @Test fun renameAndSetPage() {
        val list = listOf(e(1, "A"), e(2, "B"))
        assertEquals("Z", OutlineTree.rename(list, 2, "Z")[1].title)
        assertEquals(9, OutlineTree.setPage(list, 1, 9)[0].pageIndex)
    }
}
