package com.pdfallrounder.app.devtools

enum class DiffType { SAME, ADDED, REMOVED }

/** Line numbers are 1-based; [oldLine] is null for ADDED and [newLine] is null for REMOVED. */
data class DiffLine(val type: DiffType, val text: String, val oldLine: Int?, val newLine: Int?)

object TextDiff {
    const val MAX_LINES = 5000

    /** Bound on the Myers edit distance explored, which bounds the saved trace memory (~D^2 ints). */
    private const val MAX_EDIT_DISTANCE = 3000

    fun diff(old: String, new: String): List<DiffLine> {
        val a = splitLines(old)
        val b = splitLines(new)
        if (a.size > MAX_LINES || b.size > MAX_LINES) {
            throw DevToolException(ErrorKind.TOO_LARGE, detail = "More than $MAX_LINES lines")
        }

        var prefix = 0
        while (prefix < a.size && prefix < b.size && a[prefix] == b[prefix]) prefix++
        var suffix = 0
        while (suffix < a.size - prefix && suffix < b.size - prefix &&
            a[a.size - 1 - suffix] == b[b.size - 1 - suffix]
        ) {
            suffix++
        }

        val out = ArrayList<DiffLine>(a.size + b.size)
        for (i in 0 until prefix) out.add(DiffLine(DiffType.SAME, a[i], i + 1, i + 1))

        val midA = a.subList(prefix, a.size - suffix)
        val midB = b.subList(prefix, b.size - suffix)
        val edits = myers(midA, midB)
        var x = prefix
        var y = prefix
        for (e in edits) {
            when (e) {
                DiffType.SAME -> { out.add(DiffLine(DiffType.SAME, a[x], x + 1, y + 1)); x++; y++ }
                DiffType.REMOVED -> { out.add(DiffLine(DiffType.REMOVED, a[x], x + 1, null)); x++ }
                DiffType.ADDED -> { out.add(DiffLine(DiffType.ADDED, b[y], null, y + 1)); y++ }
            }
        }

        for (i in 0 until suffix) {
            val ai = a.size - suffix + i
            val bi = b.size - suffix + i
            out.add(DiffLine(DiffType.SAME, a[ai], ai + 1, bi + 1))
        }
        return removedBeforeAdded(out)
    }

    private fun splitLines(text: String): List<String> = if (text.isEmpty()) emptyList() else text.lines()

    /** Returns the edit script (in order) turning [a] into [b]. */
    private fun myers(a: List<String>, b: List<String>): List<DiffType> {
        val n = a.size
        val m = b.size
        if (n == 0) return List(m) { DiffType.ADDED }
        if (m == 0) return List(n) { DiffType.REMOVED }

        val max = n + m
        val off = max + 1
        val v = IntArray(2 * max + 3)
        val trace = ArrayList<IntArray>()
        var found = -1
        search@ for (d in 0..minOf(max, MAX_EDIT_DISTANCE)) {
            var k = -d
            while (k <= d) {
                var x = if (k == -d || (k != d && v[off + k - 1] < v[off + k + 1])) v[off + k + 1] else v[off + k - 1] + 1
                var y = x - k
                while (x < n && y < m && a[x] == b[y]) { x++; y++ }
                v[off + k] = x
                if (x >= n && y >= m) { found = d; break@search }
                k += 2
            }
            // Snapshot window k in [-d-1, d+1] so backtracking can read neighbours.
            trace.add(v.copyOfRange(off - d - 1, off + d + 2))
        }
        if (found < 0) {
            // Too different to trace within budget: report the block as replaced wholesale.
            return List(n) { DiffType.REMOVED } + List(m) { DiffType.ADDED }
        }

        val rev = ArrayList<DiffType>()
        var x = n
        var y = m
        for (d in found downTo 1) {
            val prev = trace[d - 1] // window for round d-1: index = k + (d - 1) + 1 = k + d
            val k = x - y
            val prevK = if (k == -d || (k != d && prev[k - 1 + d] < prev[k + 1 + d])) k + 1 else k - 1
            val prevX = prev[prevK + d]
            val prevY = prevX - prevK
            while (x > prevX && y > prevY) { rev.add(DiffType.SAME); x--; y-- }
            if (x == prevX) rev.add(DiffType.ADDED) else rev.add(DiffType.REMOVED)
            x = prevX
            y = prevY
        }
        while (x > 0 && y > 0) { rev.add(DiffType.SAME); x--; y-- }
        rev.reverse()
        return rev
    }

    private fun removedBeforeAdded(lines: List<DiffLine>): List<DiffLine> {
        val out = ArrayList<DiffLine>(lines.size)
        var i = 0
        while (i < lines.size) {
            if (lines[i].type == DiffType.SAME) {
                out.add(lines[i++])
                continue
            }
            var j = i
            while (j < lines.size && lines[j].type != DiffType.SAME) j++
            val block = lines.subList(i, j)
            out.addAll(block.filter { it.type == DiffType.REMOVED })
            out.addAll(block.filter { it.type == DiffType.ADDED })
            i = j
        }
        return out
    }
}
