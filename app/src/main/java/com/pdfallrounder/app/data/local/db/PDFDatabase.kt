package com.pdfallrounder.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PDFDocumentEntity::class, BookmarkEntity::class, TrashEntity::class],
    version = 5,
    exportSchema = true
)
abstract class PDFDatabase : RoomDatabase() {

    abstract fun pdfDao(): PDFDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun trashDao(): TrashDao

    companion object {
        @Volatile private var INSTANCE: PDFDatabase? = null

        fun getInstance(context: Context): PDFDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PDFDatabase::class.java,
                    "pdf_all_rounder.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
