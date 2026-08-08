package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.data.local.db.BookmarkDao
import com.pdfallrounder.app.data.local.db.BookmarkEntity
import com.pdfallrounder.app.data.local.db.PDFDao
import com.pdfallrounder.app.data.local.db.PDFDocumentEntity
import com.pdfallrounder.app.data.local.db.TrashDao
import com.pdfallrounder.app.data.local.db.TrashEntity
import com.pdfallrounder.app.domain.model.PDFDocument
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PDFRepository(
    private val dao: PDFDao,
    private val bookmarkDao: BookmarkDao,
    private val trashDao: TrashDao
) {

    /** Observe all documents as a reactive Flow sorted by last opened. */
    val allDocumentsFlow: Flow<List<PDFDocument>>
        get() = dao.getAllFlow().map { entities ->
            entities.map { it.toDomainModel() }
        }

    /** Snapshot of all documents (non-reactive). */
    suspend fun getAll(): List<PDFDocument> =
        dao.getAll().map { it.toDomainModel() }

    suspend fun getById(id: Long): PDFDocument? =
        dao.getById(id)?.toDomainModel()

    suspend fun getByPath(path: String): PDFDocument? =
        dao.getByPath(path)?.toDomainModel()

    suspend fun insert(doc: PDFDocument): Long =
        dao.insert(PDFDocumentEntity.fromDomainModel(doc))

    suspend fun insertAll(docs: List<PDFDocument>) =
        dao.insertAll(docs.map { PDFDocumentEntity.fromDomainModel(it) })

    suspend fun update(doc: PDFDocument) =
        dao.update(PDFDocumentEntity.fromDomainModel(doc))

    suspend fun delete(doc: PDFDocument) =
        dao.delete(PDFDocumentEntity.fromDomainModel(doc))

    suspend fun deleteById(id: Long) =
        dao.deleteById(id)

    /** Remove every row at [path] except the one with [keepId] (dup cleanup). */
    suspend fun deleteByPathExcept(path: String, keepId: Long) =
        dao.deleteByPathExcept(path, keepId)

    suspend fun deleteAll() =
        dao.deleteAll()

    suspend fun search(query: String): List<PDFDocument> =
        dao.search(query).map { it.toDomainModel() }

    suspend fun updateLastOpened(id: Long) =
        dao.updateLastOpened(id)

    suspend fun updateLastPage(id: Long, page: Int) =
        dao.updateLastPage(id, page)

    suspend fun count(): Int =
        dao.count()

    // ── Favorites ──

    /** Observe all favorited documents as a reactive Flow. */
    val favoritesFlow: Flow<List<PDFDocument>>
        get() = dao.getFavoritesFlow().map { entities ->
            entities.map { it.toDomainModel() }
        }

    /** Toggle the favorite status of a document by ID. Returns the new state. */
    suspend fun toggleFavorite(id: Long): Boolean {
        // Get current state from entity
        val entity = dao.getById(id) ?: return false
        val newState = !entity.isFavorite
        dao.updateFavorite(id, newState)
        return newState
    }

    // ── Bookmarks ──

    /** Observe all bookmarks for a document as a reactive Flow. */
    fun getBookmarksFlow(docPath: String): Flow<List<BookmarkEntity>> =
        bookmarkDao.getByDocumentPath(docPath)

    /** Check if a specific page is bookmarked. */
    suspend fun isPageBookmarked(docPath: String, page: Int): Boolean =
        bookmarkDao.getByDocumentAndPage(docPath, page) != null

    /** Add a bookmark. Returns the new ID, or -1 if it already exists. */
    suspend fun addBookmark(docPath: String, page: Int, label: String = ""): Long =
        bookmarkDao.insert(BookmarkEntity(documentPath = docPath, pageIndex = page, label = label))

    /** Remove a bookmark by document path and page index. */
    suspend fun removeBookmark(docPath: String, page: Int) =
        bookmarkDao.deleteByDocumentAndPage(docPath, page)

    /** Remove all bookmarks for a document. */
    suspend fun clearBookmarks(docPath: String) =
        bookmarkDao.deleteByDocument(docPath)

    /** Count bookmarks for a document. */
    suspend fun bookmarkCount(docPath: String): Int =
        bookmarkDao.countByDocument(docPath)

    // ── Trash ──

    /** Observe all trashed files as a reactive Flow. */
    val allTrashFlow: Flow<List<TrashEntity>>
        get() = trashDao.getAllFlow()

    /** Snapshot of all trashed files. */
    suspend fun getAllTrash(): List<TrashEntity> =
        trashDao.getAll()

    suspend fun getTrashById(id: Long): TrashEntity? =
        trashDao.getById(id)

    suspend fun getTrashByOriginalPath(path: String): TrashEntity? =
        trashDao.getByOriginalPath(path)

    suspend fun addToTrash(entity: TrashEntity): Long =
        trashDao.insert(entity)

    suspend fun removeFromTrash(id: Long) =
        trashDao.deleteById(id)

    /** Permanently delete all expired trash entries. Returns count deleted. */
    suspend fun purgeExpiredTrash(): Int =
        trashDao.deleteExpired(System.currentTimeMillis())

    /** Get expired trash entries for file cleanup. */
    suspend fun getExpiredTrash(): List<TrashEntity> =
        trashDao.getExpired(System.currentTimeMillis())

    /** Count items currently in trash. */
    suspend fun trashCount(): Int =
        trashDao.count()
}
