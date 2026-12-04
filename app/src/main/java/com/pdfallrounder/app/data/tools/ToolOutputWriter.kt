package com.pdfallrounder.app.data.tools

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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
            try {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            return result
        } catch (t: Throwable) {
            tmp.delete()
            if (t is FileSystemException) throw IOException(t.message, t)
            throw t
        }
    }
}
