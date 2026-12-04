package com.pdfallrounder.app.data.tools

import java.io.File
import java.io.IOException

object ToolOutputWriter {

    /** "Name (suffix).pdf", or "Name (part 2 of 5).pdf" for split parts; de-duplicated with " (2)", " (3)"... */
    fun targetFor(
        dir: File,
        displayName: String,
        suffix: String,
        part: Int? = null,
        partsTotal: Int? = null,
    ): File {
        val base = displayName.removeSuffix(".pdf").removeSuffix(".PDF")
        val label = if (part != null && partsTotal != null) "part $part of $partsTotal" else suffix
        val first = File(dir, "$base ($label).pdf")
        if (!first.exists()) return first
        var n = 2
        while (true) {
            val candidate = File(dir, "$base ($label) ($n).pdf")
            if (!candidate.exists()) return candidate
            n++
        }
    }

    /** Runs [write] against a temp file beside [target], then renames it into place. The temp file never survives a failure. */
    fun <T> writeAtomically(target: File, write: (tmp: File) -> T): T {
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            val result = write(tmp)
            moveInto(tmp, target)
            return result
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    /** API 24 safe: no java.nio.file. Rename, else replace-then-rename, else copy. */
    private fun moveInto(tmp: File, target: File) {
        if (tmp.renameTo(target)) return
        if (target.exists() && !target.delete()) throw IOException("Cannot replace ${target.name}")
        if (tmp.renameTo(target)) return
        try {
            tmp.copyTo(target, overwrite = true)
        } catch (e: Exception) {
            target.delete()
            throw if (e is IOException) e else IOException(e.message, e)
        }
        tmp.delete()
    }
}
