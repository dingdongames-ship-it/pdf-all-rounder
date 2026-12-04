package com.pdfallrounder.app.data.tools

/** Parts are 0-based inclusive page index ranges; [oversizedPages] are 0-based indices. */
data class SizePlan(val parts: List<IntRange>, val oversizedPages: List<Int>)

object SplitPlanner {

    fun byPageCount(pageCount: Int, pagesPerPart: Int): List<IntRange> {
        require(pagesPerPart >= 1) { "pagesPerPart must be >= 1" }
        require(pageCount >= 0) { "pageCount must be >= 0" }
        val parts = ArrayList<IntRange>()
        var start = 0
        while (start < pageCount) {
            val end = minOf(start + pagesPerPart, pageCount) - 1
            parts.add(start..end)
            start = end + 1
        }
        return parts
    }

    /**
     * Greedy grouping: keeps adding pages while (sum of page sizes) * [overhead] <= [maxBytes].
     * A page that exceeds the limit on its own becomes its own part and is listed in oversizedPages.
     */
    fun bySize(pageSizes: LongArray, maxBytes: Long, overhead: Double = 1.05): SizePlan {
        require(maxBytes >= 1) { "maxBytes must be >= 1" }
        val parts = ArrayList<IntRange>()
        val oversized = ArrayList<Int>()
        var start = 0
        var sum = 0L
        for (i in pageSizes.indices) {
            val size = pageSizes[i]
            if (size * overhead > maxBytes) {
                if (i > start) parts.add(start until i)
                parts.add(i..i)
                oversized.add(i)
                start = i + 1
                sum = 0L
            } else if ((sum + size) * overhead <= maxBytes) {
                sum += size
            } else {
                parts.add(start until i)
                start = i
                sum = size
            }
        }
        if (start < pageSizes.size) parts.add(start until pageSizes.size)
        return SizePlan(parts, oversized)
    }
}
