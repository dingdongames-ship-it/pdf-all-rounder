package com.pdfallrounder.app.data.tools

import java.io.File

/**
 * Staged inputs (cacheDir/tool-in) and run scratch folders (cacheDir/tool-tmp) are deleted when a
 * tool screen or run ends, but not if the process died first. This removes what an earlier
 * process left behind. Call it off the main thread at app start.
 */
object ToolCacheCleaner {

    private val DIRS = listOf("tool-in", "tool-tmp")

    /**
     * Deletes each entry of the tool cache folders in [cacheDir] last modified before
     * [startedAt], so nothing this process has staged or started since is touched.
     * @return the number of entries deleted.
     */
    fun clean(cacheDir: File, startedAt: Long): Int {
        var deleted = 0
        for (name in DIRS) {
            val entries = File(cacheDir, name).listFiles() ?: continue
            for (entry in entries) {
                if (entry.lastModified() < startedAt && entry.deleteRecursively()) deleted++
            }
        }
        return deleted
    }
}
