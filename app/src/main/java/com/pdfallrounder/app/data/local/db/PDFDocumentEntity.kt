package com.pdfallrounder.app.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pdfallrounder.app.domain.model.PDFDocument

@Entity(tableName = "pdf_documents")
data class PDFDocumentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val path: String,
    val fileName: String,
    val fileSizeBytes: Long = 0L,
    val pageCount: Int = 0,
    val lastPage: Int = 0,
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val addedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false
) {
    fun toDomainModel(): PDFDocument = PDFDocument(
        id = id,
        path = path,
        fileName = fileName,
        fileSizeBytes = fileSizeBytes,
        pageCount = pageCount,
        lastPage = lastPage,
        lastOpenedAt = lastOpenedAt,
        addedAt = addedAt,
        isFavorite = isFavorite
    )

    companion object {
        fun fromDomainModel(doc: PDFDocument): PDFDocumentEntity = PDFDocumentEntity(
            id = doc.id,
            path = doc.path,
            fileName = doc.fileName,
            fileSizeBytes = doc.fileSizeBytes,
            pageCount = doc.pageCount,
            lastPage = doc.lastPage,
            lastOpenedAt = doc.lastOpenedAt,
            addedAt = doc.addedAt,
            isFavorite = doc.isFavorite
        )
    }
}
