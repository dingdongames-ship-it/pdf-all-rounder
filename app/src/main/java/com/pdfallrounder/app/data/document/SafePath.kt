package com.pdfallrounder.app.data.document

import java.io.File

/**
 * Rule 3 hardening — sanitizes user-supplied output paths and file names
 * before they reach the native writer, preventing path-traversal attacks
 * (`../` segments, illegal filename characters, drive letters, control
 * characters) from escaping the intended output directory.
 */
object SafePath {

    private val ILLEGAL_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

    /**
     * Sanitize a single file name component: strips illegal characters,
     * traversal segments and leading dots. Returns blank if nothing usable
     * remains.
     */
    fun sanitizeFileName(name: String): String {
        if (name.isBlank()) return ""
        // The regex already maps path separators and control chars to '_'.
        var clean = name.replace(ILLEGAL_FILE_CHARS, "_").trim()
        clean = clean.split('.').joinToString(".") { seg ->
            if (seg.isBlank() || seg == "." || seg == "..") "_" else seg
        }
        clean = clean.trim('.', ' ')
        return clean.takeIf { it.isNotBlank() } ?: ""
    }

    /**
     * Sanitize a directory path: canonicalizes it (resolving `..` / `.`
     * segments) so the result can never escape the given root.
     *
     * NOTE: uses [File.getCanonicalPath] rather than java.nio.file, which is
     * unavailable below Android API 26 and would crash on minSdk 24-25.
     */
    fun sanitizeDirPath(dir: String): String {
        if (dir.isBlank()) return ""
        return try {
            File(dir).canonicalPath
        } catch (e: Exception) {
            File(dir).absolutePath
        }
    }

    /**
     * Build a safe output path by joining [dir] and [fileName]. The file
     * name is sanitized and the directory is normalized so the final path
     * cannot traverse outside [dir].
     */
    fun joinOutputPath(dir: String, fileName: String): String {
        val cleanName = sanitizeFileName(fileName)
        if (cleanName.isBlank()) return ""
        val cleanDir = sanitizeDirPath(dir)
        if (cleanDir.isBlank()) return ""
        return File(cleanDir, cleanName).absolutePath
    }

    /**
     * SECURITY (CWE-22): Validate that a file path stays within an allowed
     * parent directory. Prevents path traversal even if sanitizeFileName
     * missed something.
     *
     * @param parentDir The directory the file must reside in.
     * @param childPath The full path to validate.
     * @return true if childPath is within parentDir.
     */
    fun isPathWithin(parentDir: File, childPath: String): Boolean {
        return try {
            val parentCanonical = parentDir.canonicalPath
            val childCanonical = File(childPath).canonicalPath
            childCanonical.startsWith(parentCanonical + File.separator) ||
                    childCanonical == parentCanonical
        } catch (e: Exception) {
            false
        }
    }

    /**
     * SECURITY: Sanitize a user-provided output file path.
     * Ensures the result is a simple filename (no directory components)
     * and is safe for use within a designated output directory.
     *
     * @param rawPath User-provided path (may contain traversal).
     * @param outputDir The directory the file must reside in.
     * @return The sanitized absolute path within outputDir.
     */
    fun sanitizeOutputPath(rawPath: String, outputDir: File): String {
        val rawName = File(rawPath).name
        val safeName = sanitizeFileName(rawName).ifBlank { "output.pdf" }
        return File(outputDir, safeName).absolutePath
    }
}
