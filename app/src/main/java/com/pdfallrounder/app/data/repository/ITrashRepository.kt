package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.data.local.db.TrashEntity
import kotlinx.coroutines.flow.Flow

/**
 * Interface for trash/recycle bin operations.
 * 
 * This is the seam for trash management. Two adapters justify
 * the interface: TrashRepositoryImpl (prod) and InMemoryTrashRepository (tests).
 */
interface ITrashRepository {
    
    /** Observe all trashed files as a reactive Flow. */
    val allTrashFlow: Flow<List<TrashEntity>>
    
    /** Snapshot of all trashed files. */
    suspend fun getAllTrash(): List<TrashEntity>
    
    suspend fun getTrashById(id: Long): TrashEntity?
    
    suspend fun getTrashByOriginalPath(path: String): TrashEntity?
    
    suspend fun addToTrash(entity: TrashEntity): Long
    
    suspend fun removeFromTrash(id: Long)

    /** Remove multiple items from trash by their IDs. */
    suspend fun removeByIds(ids: List<Long>): Int

    /** Get multiple trash entries by their IDs. */
    suspend fun getByIds(ids: List<Long>): List<TrashEntity>
    
    /** Permanently delete all expired trash entries. Returns count deleted. */
    suspend fun purgeExpiredTrash(): Int
    
    /** Get expired trash entries for file cleanup. */
    suspend fun getExpiredTrash(): List<TrashEntity>
    
    /** Count items currently in trash. */
    suspend fun trashCount(): Int
}