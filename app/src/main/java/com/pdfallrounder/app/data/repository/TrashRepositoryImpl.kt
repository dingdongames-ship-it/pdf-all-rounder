package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.data.local.db.TrashDao
import com.pdfallrounder.app.data.local.db.TrashEntity
import kotlinx.coroutines.flow.Flow

/**
 * Implementation of [ITrashRepository] backed by Room database.
 * 
 * This is the production adapter. For tests, use InMemoryTrashRepository.
 */
class TrashRepositoryImpl(
    private val trashDao: TrashDao
) : ITrashRepository {

    /** Observe all trashed files as a reactive Flow. */
    override val allTrashFlow: Flow<List<TrashEntity>>
        get() = trashDao.getAllFlow()

    /** Snapshot of all trashed files. */
    override suspend fun getAllTrash(): List<TrashEntity> =
        trashDao.getAll()

    override suspend fun getTrashById(id: Long): TrashEntity? =
        trashDao.getById(id)

    override suspend fun getTrashByOriginalPath(path: String): TrashEntity? =
        trashDao.getByOriginalPath(path)

    override suspend fun addToTrash(entity: TrashEntity): Long =
        trashDao.insert(entity)

    override suspend fun removeFromTrash(id: Long) =
        trashDao.deleteById(id)

    override suspend fun removeByIds(ids: List<Long>): Int =
        trashDao.deleteByIds(ids)

    override suspend fun getByIds(ids: List<Long>): List<TrashEntity> =
        trashDao.getByIds(ids)

    /** Permanently delete all expired trash entries. Returns count deleted. */
    override suspend fun purgeExpiredTrash(): Int =
        trashDao.deleteExpired(System.currentTimeMillis())

    /** Get expired trash entries for file cleanup. */
    override suspend fun getExpiredTrash(): List<TrashEntity> =
        trashDao.getExpired(System.currentTimeMillis())

    /** Count items currently in trash. */
    override suspend fun trashCount(): Int =
        trashDao.count()
}