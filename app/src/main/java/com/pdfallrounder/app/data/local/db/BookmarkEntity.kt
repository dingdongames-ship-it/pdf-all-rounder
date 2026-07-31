package com.pdfallrounder.app.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A user-created bookmark on a specific page of a PDF document.
 * Each bookmark is unique per (documentPath, pageIndex) pair.
 */
@Entity(
    tableName = "bookmarks",
    indices = [
        Index(value = ["documentPath", "pageIndex"], unique = true)
    ]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val documentPath: String,
    val pageIndex: Int,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
