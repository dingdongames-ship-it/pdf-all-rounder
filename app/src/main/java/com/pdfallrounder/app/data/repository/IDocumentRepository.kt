package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.domain.model.PDFDocument
import kotlinx.coroutines.flow.Flow

/**
 * Interface for document CRUD operations and favorites.
 * 
 * This is the primary seam for document management. Two adapters justify
 * the interface: DocumentRepositoryImpl (prod) and InMemoryDocumentRepository (tests).
 */
interface IDocumentRepository {
    
    // ── Document CRUD ──
    
    /** Observe all documents as a reactive Flow sorted by last opened. */
    val allDocumentsFlow: Flow<List<PDFDocument>>
    
    /** Snapshot of all documents (non-reactive). */
    suspend fun getAll(): List<PDFDocument>
    
    suspend fun getById(id: Long): PDFDocument?
    
    suspend fun getByPath(path: String): PDFDocument?
    
    suspend fun insert(doc: PDFDocument): Long
    
    suspend fun insertAll(docs: List<PDFDocument>)
    
    suspend fun update(doc: PDFDocument)
    
    suspend fun delete(doc: PDFDocument)
    
    suspend fun deleteById(id: Long)
    
    /** Remove every row at [path] except the one with [keepId] (dup cleanup). */
    suspend fun deleteByPathExcept(path: String, keepId: Long)
    
    suspend fun deleteAll()
    
    suspend fun search(query: String): List<PDFDocument>
    
    suspend fun updateLastOpened(id: Long)
    
    suspend fun updateLastPage(id: Long, page: Int)
    
    suspend fun count(): Int
    
    // ── Favorites ──
    
    /** Observe all favorited documents as a reactive Flow. */
    val favoritesFlow: Flow<List<PDFDocument>>
    
    /** Toggle the favorite status of a document by ID. Returns the new state. */
    suspend fun toggleFavorite(id: Long): Boolean
}