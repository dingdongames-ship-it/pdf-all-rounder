package com.pdfallrounder.app.devtools

import android.os.Bundle

/** Messenger protocol between [RegexWorkerClient] and [RegexWorkerService]: plain types only. */
internal object RegexWire {
    const val MSG_HELLO = 1
    const val MSG_RUN = 2
    const val MSG_HELLO_REPLY = 3
    const val MSG_RUN_REPLY = 4

    const val STATUS_OK = 0
    const val STATUS_REJECTED = 1
    const val STATUS_ERROR = 2

    /** Group text is shortened to this many characters so a reply stays well under the binder limit. */
    const val MAX_GROUP_CHARS = 200

    /** Total characters of group text in one reply; past this the result is marked truncated. */
    const val MAX_PAYLOAD_CHARS = 200_000

    private const val K_ID = "id"
    private const val K_PID = "pid"
    private const val K_PATTERN = "pattern"
    private const val K_FLAGS = "flags"
    private const val K_TEXT = "text"
    private const val K_STATUS = "status"
    private const val K_KIND = "kind"
    private const val K_STARTS = "starts"
    private const val K_ENDS = "ends"
    private const val K_GROUP_COUNTS = "groupCounts"
    private const val K_GROUPS = "groups"
    private const val K_TRUNCATED = "truncated"
    private const val K_TIMED_OUT = "timedOut"
    private const val K_BUSY = "busy"

    fun flagsToBits(flags: Set<RegexFlag>): Int = flags.fold(0) { acc, f -> acc or (1 shl f.ordinal) }

    fun bitsToFlags(bits: Int): Set<RegexFlag> =
        RegexFlag.values().filter { bits and (1 shl it.ordinal) != 0 }.toSet()

    class Request(val id: Int, val pattern: String, val flags: Set<RegexFlag>, val text: String)

    fun request(id: Int, pattern: String, flags: Set<RegexFlag>, text: String): Bundle = Bundle().apply {
        putInt(K_ID, id)
        putString(K_PATTERN, pattern)
        putInt(K_FLAGS, flagsToBits(flags))
        putString(K_TEXT, text)
    }

    fun readRequest(b: Bundle): Request? {
        val pattern = b.getString(K_PATTERN) ?: return null
        val text = b.getString(K_TEXT) ?: return null
        return Request(b.getInt(K_ID), pattern, bitsToFlags(b.getInt(K_FLAGS)), text)
    }

    fun hello(pid: Int): Bundle = Bundle().apply { putInt(K_PID, pid) }

    fun readPid(b: Bundle): Int = b.getInt(K_PID, -1)

    fun readId(b: Bundle): Int = b.getInt(K_ID, -1)

    fun success(id: Int, run: RegexRun): Bundle {
        val starts = ArrayList<Int>()
        val ends = ArrayList<Int>()
        val counts = ArrayList<Int>()
        val groups = ArrayList<String?>()
        var budget = MAX_PAYLOAD_CHARS
        var truncated = run.truncated
        for (m in run.matches) {
            val shortened = m.groups.map { it?.take(MAX_GROUP_CHARS) }
            val cost = shortened.sumOf { it?.length ?: 0 }
            if (cost > budget) {
                truncated = true
                break
            }
            budget -= cost
            starts.add(m.range.first)
            ends.add(m.range.last + 1)
            counts.add(shortened.size)
            groups.addAll(shortened)
        }
        return Bundle().apply {
            putInt(K_ID, id)
            putInt(K_STATUS, STATUS_OK)
            putIntArray(K_STARTS, starts.toIntArray())
            putIntArray(K_ENDS, ends.toIntArray())
            putIntArray(K_GROUP_COUNTS, counts.toIntArray())
            putStringArray(K_GROUPS, groups.toTypedArray())
            putBoolean(K_TRUNCATED, truncated)
            putBoolean(K_TIMED_OUT, run.timedOut)
            putBoolean(K_BUSY, run.busy)
        }
    }

    fun rejected(id: Int, kind: ErrorKind): Bundle = Bundle().apply {
        putInt(K_ID, id)
        putInt(K_STATUS, STATUS_REJECTED)
        putInt(K_KIND, kind.ordinal)
    }

    fun error(id: Int): Bundle = Bundle().apply {
        putInt(K_ID, id)
        putInt(K_STATUS, STATUS_ERROR)
    }

    /** Never throws: a malformed reply becomes [RegexResponse.Failed]. */
    fun readResponse(b: Bundle): RegexResponse = try {
        when (b.getInt(K_STATUS, STATUS_ERROR)) {
            STATUS_OK -> {
                val starts = b.getIntArray(K_STARTS) ?: IntArray(0)
                val ends = b.getIntArray(K_ENDS) ?: IntArray(0)
                val counts = b.getIntArray(K_GROUP_COUNTS) ?: IntArray(0)
                val groups = b.getStringArray(K_GROUPS) ?: emptyArray()
                var g = 0
                val matches = starts.indices.map { i ->
                    val list = (0 until counts[i]).map { groups[g++] }
                    RegexMatch(starts[i] until ends[i], list)
                }
                RegexResponse.Done(
                    RegexRun(matches, b.getBoolean(K_TRUNCATED), b.getBoolean(K_TIMED_OUT), b.getBoolean(K_BUSY)),
                )
            }
            STATUS_REJECTED -> RegexResponse.Rejected(ErrorKind.values()[b.getInt(K_KIND)])
            else -> RegexResponse.Failed
        }
    } catch (e: RuntimeException) {
        RegexResponse.Failed
    }
}
