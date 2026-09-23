package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.data.local.db.BookmarkDao
import com.pdfallrounder.app.data.local.db.BookmarkEntity
import kotlinx.coroutines.flow.Flow

/**
 * Implementation of [IBookmarkRepository] backed by Room database.
 * 
 * This is the production adapter. For tests, use InMemoryBookmarkRepository.
 */
class BookmarkRepositoryImpl(
    private val bookmarkDao: BookmarkDao
) : IBookmarkRepository {

    /** Observe all bookmarks for a document as a reactive Flow. */
    override fun getBookmarksFlow(docPath: String): Flow<List<BookmarkEntity>> =
        bookmarkDao.getByDocumentPath(docPath)

    /** Check if a specific page is bookmarked. */
    override suspend fun isPageBookmarked(docPath: String, page: Int): Boolean =
        bookmarkDao.getByDocumentAndPage(docPath, page) != null

    /** Add a bookmark. Returns the new ID, or -1 if it already exists. */
    override suspend fun addBookmark(docPath: String, page: Int, label: String): Long =
        bookmarkDao.insert(BookmarkEntity(documentPath = docPath, pageIndex = page, label = label))

    /** Remove a bookmark by document path and page index. */
    override suspend fun removeBookmark(docPath: String, page: Int) =
        bookmarkDao.deleteByDocumentAndPage(docPath, page)

    /** Remove all bookmarks for a document. */
    override suspend fun clearBookmarks(docPath: String) =
        bookmarkDao.deleteByDocument(docPath)

    /** Count bookmarks for a document. */
    override suspend fun bookmarkCount(docPath: String): Int =
        bookmarkDao.countByDocument(docPath)
}