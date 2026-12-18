package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.data.local.db.BookmarkEntity
import kotlinx.coroutines.flow.Flow

/**
 * Interface for bookmark operations.
 * 
 * This is the seam for bookmark management. Two adapters justify
 * the interface: BookmarkRepositoryImpl (prod) and InMemoryBookmarkRepository (tests).
 */
interface IBookmarkRepository {
    
    /** Observe all bookmarks for a document as a reactive Flow. */
    fun getBookmarksFlow(docPath: String): Flow<List<BookmarkEntity>>
    
    /** Check if a specific page is bookmarked. */
    suspend fun isPageBookmarked(docPath: String, page: Int): Boolean
    
    /** Add a bookmark. Returns the new ID, or -1 if it already exists. */
    suspend fun addBookmark(docPath: String, page: Int, label: String = ""): Long
    
    /** Remove a bookmark by document path and page index. */
    suspend fun removeBookmark(docPath: String, page: Int)
    
    /** Remove all bookmarks for a document. */
    suspend fun clearBookmarks(docPath: String)
    
    /** Count bookmarks for a document. */
    suspend fun bookmarkCount(docPath: String): Int
}