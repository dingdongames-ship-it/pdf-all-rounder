package com.pdfallrounder.app.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A PDF file that was moved to the recycle bin.
 * The original file is relocated to a hidden `.trash` directory.
 * After [expiresAt], the file is permanently deleted.
 */
@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val originalPath: String,
    val trashPath: String,
    val fileName: String,
    val fileSizeBytes: Long = 0L,
    val deletedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000 // 30 days
)
