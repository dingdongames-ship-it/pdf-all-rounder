package com.pdfallrounder.app.domain.model

/**
 * Domain entity representing a PDF document stored on device.
 * This model is used throughout the app (reader, editor, converter) and
 * is decoupled from the Room entity and the native PDFium handle.
 */
data class PDFDocument(
    val id: Long = 0,
    val path: String,
    val fileName: String,
    val fileSizeBytes: Long = 0L,
    val pageCount: Int = 0,
    val lastPage: Int = 0,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false
)
