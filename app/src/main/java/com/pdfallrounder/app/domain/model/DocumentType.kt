package com.pdfallrounder.app.domain.model

/**
 * Category of a supported document file, derived from its extension.
 * Kept decoupled from storage so the indexer can scan all formats while
 * the UI (dashboard tabs, icons, routing) switches on this enum.
 */
enum class DocumentType(val extensions: Set<String>, val categoryLabel: String) {
    PDF(setOf("pdf"), "PDF"),
    WORD(setOf("doc", "docx"), "Word"),
    EXCEL(setOf("xls", "xlsx"), "Excel"),
    POWERPOINT(setOf("ppt", "pptx"), "PPT"),
    TEXT(setOf("txt", "rtf", "log", "md", "csv"), "Text"),
    OTHER(emptySet(), "Other");

    /** True if this is a readable, supported document format. */
    val isSupported: Boolean get() = this != OTHER

    companion object {
        /** Classify a file by its file name/extension. */
        fun fromFileName(fileName: String): DocumentType {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: OTHER
        }

        fun fromPath(path: String): DocumentType =
            fromFileName(path.substringAfterLast('/').substringAfterLast('\\'))

        /** Whether [ext] (without dot) is a supported document extension. */
        fun isSupportedExtension(ext: String): Boolean =
            ext.isNotEmpty() && entries.any { it != OTHER && ext.lowercase() in it.extensions }

        /** Tab order for the dashboard category filter. */
        val categories: List<DocumentType> = listOf(PDF, WORD, EXCEL, POWERPOINT, TEXT)
    }
}
