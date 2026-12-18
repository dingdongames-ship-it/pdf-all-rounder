package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.data.local.db.PDFDao
import com.pdfallrounder.app.data.local.db.PDFDocumentEntity
import com.pdfallrounder.app.domain.model.PDFDocument
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Implementation of [IDocumentRepository] backed by Room database.
 * 
 * This is the production adapter. For tests, use InMemoryDocumentRepository.
 */
class DocumentRepositoryImpl(
    private val dao: PDFDao
) : IDocumentRepository {

    /** Observe all documents as a reactive Flow sorted by last opened. */
    override val allDocumentsFlow: Flow<List<PDFDocument>>
        get() = dao.getAllFlow().map { entities ->
            entities.map { it.toDomainModel() }
        }

    /** Snapshot of all documents (non-reactive). */
    override suspend fun getAll(): List<PDFDocument> =
        dao.getAll().map { it.toDomainModel() }

    override suspend fun getById(id: Long): PDFDocument? =
        dao.getById(id)?.toDomainModel()

    override suspend fun getByPath(path: String): PDFDocument? =
        dao.getByPath(path)?.toDomainModel()

    override suspend fun insert(doc: PDFDocument): Long =
        dao.insert(PDFDocumentEntity.fromDomainModel(doc))

    override suspend fun insertAll(docs: List<PDFDocument>) =
        dao.insertAll(docs.map { PDFDocumentEntity.fromDomainModel(it) })

    override suspend fun update(doc: PDFDocument) =
        dao.update(PDFDocumentEntity.fromDomainModel(doc))

    override suspend fun delete(doc: PDFDocument) =
        dao.delete(PDFDocumentEntity.fromDomainModel(doc))

    override suspend fun deleteById(id: Long) =
        dao.deleteById(id)

    /** Remove every row at [path] except the one with [keepId] (dup cleanup). */
    override suspend fun deleteByPathExcept(path: String, keepId: Long) =
        dao.deleteByPathExcept(path, keepId)

    override suspend fun deleteAll() =
        dao.deleteAll()

    override suspend fun search(query: String): List<PDFDocument> =
        dao.search(query).map { it.toDomainModel() }

    override suspend fun updateLastOpened(id: Long) =
        dao.updateLastOpened(id)

    override suspend fun updateLastPage(id: Long, page: Int) =
        dao.updateLastPage(id, page)

    override suspend fun count(): Int =
        dao.count()

    // ── Favorites ──

    /** Observe all favorited documents as a reactive Flow. */
    override val favoritesFlow: Flow<List<PDFDocument>>
        get() = dao.getFavoritesFlow().map { entities ->
            entities.map { it.toDomainModel() }
        }

    /** Toggle the favorite status of a document by ID. Returns the new state. */
    override suspend fun toggleFavorite(id: Long): Boolean {
        // Get current state from entity
        val entity = dao.getById(id) ?: return false
        val newState = !entity.isFavorite
        dao.updateFavorite(id, newState)
        return newState
    }
}