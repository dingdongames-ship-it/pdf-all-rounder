package com.pdfallrounder.app.data.tools

/** One bookmark in display order; [depth] 0 is top level. */
data class OutlineEntry(val id: Long, val title: String, val pageIndex: Int, val depth: Int)

/**
 * Pure editing operations over a flat outline list. An entry's children are the contiguous run of
 * following entries with greater depth. Every function returns a new list; invalid ids or moves
 * return the list unchanged.
 */
object OutlineTree {

    /** Parses the native flat triples [title, pageIndex, depth, ...]; ids are assigned 1..n. */
    fun fromNative(raw: Array<String>): List<OutlineEntry> {
        val out = ArrayList<OutlineEntry>(raw.size / 3)
        var i = 0
        while (i + 2 < raw.size) {
            out.add(
                OutlineEntry(
                    id = (out.size + 1).toLong(),
                    title = raw[i],
                    pageIndex = raw[i + 1].toIntOrNull() ?: 0,
                    depth = (raw[i + 2].toIntOrNull() ?: 0).coerceAtLeast(0),
                ),
            )
            i += 3
        }
        return out
    }

    /** [after] is an entry id; null appends at depth 0. Inserts after that entry's whole block, at its depth. */
    fun add(list: List<OutlineEntry>, after: Int?, title: String, pageIndex: Int): List<OutlineEntry> {
        val newId = (list.maxOfOrNull { it.id } ?: 0L) + 1
        if (after == null) return list + OutlineEntry(newId, title, pageIndex, 0)
        val idx = indexOf(list, after.toLong()) ?: return list
        val end = blockEnd(list, idx)
        val entry = OutlineEntry(newId, title, pageIndex, list[idx].depth)
        return list.subList(0, end) + entry + list.subList(end, list.size)
    }

    fun rename(list: List<OutlineEntry>, id: Long, title: String): List<OutlineEntry> =
        list.map { if (it.id == id) it.copy(title = title) else it }

    fun setPage(list: List<OutlineEntry>, id: Long, pageIndex: Int): List<OutlineEntry> =
        list.map { if (it.id == id) it.copy(pageIndex = pageIndex) else it }

    fun moveUp(list: List<OutlineEntry>, id: Long): List<OutlineEntry> {
        val idx = indexOf(list, id) ?: return list
        val prev = previousSibling(list, idx) ?: return list
        val end = blockEnd(list, idx)
        return list.subList(0, prev) + list.subList(idx, end) + list.subList(prev, idx) + list.subList(end, list.size)
    }

    fun moveDown(list: List<OutlineEntry>, id: Long): List<OutlineEntry> {
        val idx = indexOf(list, id) ?: return list
        val end = blockEnd(list, idx)
        if (end >= list.size || list[end].depth != list[idx].depth) return list
        val nextEnd = blockEnd(list, end)
        return list.subList(0, idx) + list.subList(end, nextEnd) + list.subList(idx, end) + list.subList(nextEnd, list.size)
    }

    fun indent(list: List<OutlineEntry>, id: Long): List<OutlineEntry> {
        val idx = indexOf(list, id) ?: return list
        if (previousSibling(list, idx) == null) return list
        return shiftBlock(list, idx, +1)
    }

    fun outdent(list: List<OutlineEntry>, id: Long): List<OutlineEntry> {
        val idx = indexOf(list, id) ?: return list
        if (list[idx].depth == 0) return list
        return shiftBlock(list, idx, -1)
    }

    fun delete(list: List<OutlineEntry>, id: Long): List<OutlineEntry> {
        val idx = indexOf(list, id) ?: return list
        return list.subList(0, idx) + list.subList(blockEnd(list, idx), list.size)
    }

    private fun indexOf(list: List<OutlineEntry>, id: Long): Int? =
        list.indexOfFirst { it.id == id }.takeIf { it >= 0 }

    /** Index just past the entry at [idx] and all of its children. */
    private fun blockEnd(list: List<OutlineEntry>, idx: Int): Int {
        val depth = list[idx].depth
        var end = idx + 1
        while (end < list.size && list[end].depth > depth) end++
        return end
    }

    /** Start index of the sibling directly before [idx] (same depth, same parent), or null. */
    private fun previousSibling(list: List<OutlineEntry>, idx: Int): Int? {
        val depth = list[idx].depth
        for (i in idx - 1 downTo 0) {
            if (list[i].depth == depth) return i
            if (list[i].depth < depth) return null
        }
        return null
    }

    private fun shiftBlock(list: List<OutlineEntry>, idx: Int, delta: Int): List<OutlineEntry> {
        val end = blockEnd(list, idx)
        return list.mapIndexed { i, e ->
            if (i in idx until end) e.copy(depth = (e.depth + delta).coerceAtLeast(0)) else e
        }
    }
}
