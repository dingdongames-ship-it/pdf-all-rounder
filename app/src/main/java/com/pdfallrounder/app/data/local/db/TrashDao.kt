package com.pdfallrounder.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrashDao {

    @Query("SELECT * FROM trash ORDER BY deletedAt DESC")
    fun getAllFlow(): Flow<List<TrashEntity>>

    @Query("SELECT * FROM trash ORDER BY deletedAt DESC")
    suspend fun getAll(): List<TrashEntity>

    @Query("SELECT * FROM trash WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TrashEntity?

    @Query("SELECT * FROM trash WHERE originalPath = :path LIMIT 1")
    suspend fun getByOriginalPath(path: String): TrashEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TrashEntity): Long

    @Query("DELETE FROM trash WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM trash WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>): Int

    @Query("SELECT * FROM trash WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<TrashEntity>

    @Query("DELETE FROM trash WHERE expiresAt <= :timestamp")
    suspend fun deleteExpired(timestamp: Long): Int

    @Query("SELECT * FROM trash WHERE expiresAt <= :timestamp")
    suspend fun getExpired(timestamp: Long): List<TrashEntity>

    @Query("SELECT COUNT(*) FROM trash")
    suspend fun count(): Int
}
