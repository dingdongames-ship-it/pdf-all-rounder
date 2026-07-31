package com.pdfallrounder.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {

    @Query("SELECT * FROM bookmarks WHERE documentPath = :docPath ORDER BY pageIndex ASC")
    fun getByDocumentPath(docPath: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE documentPath = :docPath AND pageIndex = :page LIMIT 1")
    suspend fun getByDocumentAndPage(docPath: String, page: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE documentPath = :docPath AND pageIndex = :page")
    suspend fun deleteByDocumentAndPage(docPath: String, page: Int)

    @Query("DELETE FROM bookmarks WHERE documentPath = :docPath")
    suspend fun deleteByDocument(docPath: String)

    @Query("SELECT COUNT(*) FROM bookmarks WHERE documentPath = :docPath")
    suspend fun countByDocument(docPath: String): Int
}
