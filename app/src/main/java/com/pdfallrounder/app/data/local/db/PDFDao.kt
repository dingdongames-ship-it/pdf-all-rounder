package com.pdfallrounder.app.data.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PDFDao {

    @Query("SELECT * FROM pdf_documents ORDER BY lastOpenedAt DESC")
    fun getAllFlow(): Flow<List<PDFDocumentEntity>>

    @Query("SELECT * FROM pdf_documents ORDER BY lastOpenedAt DESC")
    suspend fun getAll(): List<PDFDocumentEntity>

    @Query("SELECT * FROM pdf_documents WHERE id = :id")
    suspend fun getById(id: Long): PDFDocumentEntity?

    @Query("SELECT * FROM pdf_documents WHERE path = :path LIMIT 1")
    suspend fun getByPath(path: String): PDFDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PDFDocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<PDFDocumentEntity>)

    @Update
    suspend fun update(entity: PDFDocumentEntity)

    @Delete
    suspend fun delete(entity: PDFDocumentEntity)

    @Query("DELETE FROM pdf_documents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pdf_documents WHERE path = :path AND id != :keepId")
    suspend fun deleteByPathExcept(path: String, keepId: Long)

    @Query("DELETE FROM pdf_documents")
    suspend fun deleteAll()

    @Query("SELECT * FROM pdf_documents WHERE fileName LIKE '%' || :query || '%' ORDER BY fileName ASC")
    suspend fun search(query: String): List<PDFDocumentEntity>

    @Query("UPDATE pdf_documents SET lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun updateLastOpened(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE pdf_documents SET lastPage = :page WHERE id = :id")
    suspend fun updateLastPage(id: Long, page: Int)

    @Query("SELECT * FROM pdf_documents WHERE isFavorite = 1 ORDER BY lastOpenedAt DESC")
    fun getFavoritesFlow(): Flow<List<PDFDocumentEntity>>

    @Query("UPDATE pdf_documents SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean)

    @Query("SELECT COUNT(*) FROM pdf_documents")
    suspend fun count(): Int
}
