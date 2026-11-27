package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.indexer.PDFFileIndexer
import com.pdfallrounder.app.data.local.db.TrashEntity
import com.pdfallrounder.app.data.repository.DocumentRepositoryImpl
import com.pdfallrounder.app.data.repository.IDocumentRepository
import com.pdfallrounder.app.data.repository.ITrashRepository
import com.pdfallrounder.app.data.repository.TrashRepositoryImpl
import com.pdfallrounder.app.data.document.SafePath
import com.pdfallrounder.app.domain.model.PDFDocument
import com.pdfallrounder.app.presentation.permission.StoragePermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FileListViewModel(application: Application) : AndroidViewModel(application) {

    private val documentRepository: IDocumentRepository by lazy {
        val app = getApplication<PDFAllRounderApp>()
        DocumentRepositoryImpl(app.database.pdfDao())
    }
    private val trashRepository: ITrashRepository by lazy {
        val app = getApplication<PDFAllRounderApp>()
        TrashRepositoryImpl(app.database.trashDao())
    }
    private val indexer: PDFFileIndexer by lazy {
        PDFFileIndexer(documentRepository, viewModelScope)
    }

    /** Reactive document list from Room. */
    val documents: StateFlow<List<PDFDocument>> = documentRepository.allDocumentsFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Whether the app has full storage access permission. */
    private val _storagePermissionGranted = MutableStateFlow(false)
    val storagePermissionGranted: StateFlow<Boolean> = _storagePermissionGranted.asStateFlow()

    /** Whether the initial file scan is running. */
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /** Reactive list of favorites from Room. */
    val favorites: StateFlow<List<PDFDocument>> = documentRepository.favoritesFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Count of favorited documents. */
    val favoriteCount: StateFlow<Int> = favorites
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    /** Search query text. */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    init {
        checkPermission()
        purgeExpiredTrash()
    }

    private fun checkPermission() {
        val ctx = getApplication<Application>()
        _storagePermissionGranted.value = StoragePermissionHelper.hasPermission(ctx)
        if (_storagePermissionGranted.value) {
            triggerScan()
        }
    }

    /** Call this after the user grants the permission via settings. */
    fun onPermissionResult(granted: Boolean) {
        _storagePermissionGranted.value = granted
        if (granted) {
            triggerScan()
        }
    }

    /** Start the full background scan + file watchers. */
    fun triggerScan() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                indexer.fullScan()
                indexer.startWatching()
            } finally {
                _isScanning.value = false
            }
        }
    }

    /** Toggle the favorite status of a document. */
    fun toggleFavorite(document: PDFDocument) {
        viewModelScope.launch {
            documentRepository.toggleFavorite(document.id)
        }
    }

    /** Create a copy of the document with "_copy" appended to the filename. */
    fun duplicateDocument(document: PDFDocument) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val src = java.io.File(document.path)
                    if (!src.exists()) return@withContext

                    val baseName = document.fileName.substringBeforeLast('.')
                    val ext = document.fileName.substringAfterLast('.', "pdf")
                    var copyName = "${baseName}_copy.$ext"
                    var dest = java.io.File(src.parentFile, copyName)
                    var counter = 1
                    while (dest.exists()) {
                        copyName = "${baseName}_copy($counter).$ext"
                        dest = java.io.File(src.parentFile, copyName)
                        counter++
                    }

                    src.copyTo(dest)
                    triggerScan()
                } catch (_: Exception) {
                    // Failed to duplicate
                }
            }
        }
    }

    /** Update the search query — filters are applied by the DAO query. */
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /**
     * Import a document picked via the Storage Access Framework picker.
     * Copies the content:// source into app-private storage (the native
     * PDFium/Office readers open real file paths, not content URIs), indexes
     * it in Room, and returns the created [PDFDocument] (null on failure).
     */
    suspend fun importDocument(uri: Uri, displayName: String?): PDFDocument? {
        val app = getApplication<Application>()
        val safeName = displayName
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?.take(120)
            ?: "imported_${System.currentTimeMillis()}.pdf"

        val destDir = java.io.File(app.filesDir, "imported")
        // A picker can return different documents with the same display name.
        // Give every import its own path instead of overwriting an earlier file.
        val dest = java.io.File(destDir, "${java.util.UUID.randomUUID()}_$safeName")

        val ok = withContext(Dispatchers.IO) {
            try {
                destDir.mkdirs()
                app.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: return@withContext false
                true
            } catch (e: Exception) {
                android.util.Log.e("FileListViewModel", "import failed: $e")
                false
            }
        }
        if (!ok || !dest.exists() || dest.length() == 0L) {
            withContext(Dispatchers.IO) { dest.delete() }
            return null
        }

        val doc = PDFDocument(
            path = dest.absolutePath,
            fileName = safeName,
            fileSizeBytes = dest.length(),
            addedAt = System.currentTimeMillis(),
            lastOpenedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            documentRepository.insert(doc)
            // Make sure the fresh import shows up immediately and stays indexed.
            documentRepository.getByPath(doc.path)
        }
        return doc
    }

    /** Mark a document as recently opened. */
    fun markOpened(document: PDFDocument) {
        viewModelScope.launch {
            documentRepository.updateLastOpened(document.id)
        }
    }

    /** Move a document to the recycle bin (moves file to .trash, removes from index). */
    fun moveToTrash(document: PDFDocument) {
        viewModelScope.launch {
            val trashDir = java.io.File(getApplication<Application>().filesDir, ".trash")
            // SECURITY (CWE-22): Sanitize filename to prevent path traversal.
            val safeTrashName = SafePath.sanitizeFileName(document.fileName).ifBlank { "trashed.pdf" }
            val trashFile = java.io.File(trashDir, "${System.currentTimeMillis()}_${safeTrashName}")

            // File I/O happens on the IO dispatcher — never on the main thread.
            val moved = withContext(Dispatchers.IO) {
                trashDir.mkdirs()
                try {
                    // renameTo fails across filesystems (external storage →
                    // internal filesDir), so copy then delete instead.
                    val source = java.io.File(document.path)
                    source.copyTo(trashFile, overwrite = true)
                    source.delete()
                } catch (t: Exception) {
                    false
                }
            }
            if (moved) {
                trashRepository.addToTrash(
                    TrashEntity(
                        originalPath = document.path,
                        trashPath = trashFile.absolutePath,
                        fileName = document.fileName,
                        fileSizeBytes = document.fileSizeBytes
                    )
                )
                documentRepository.deleteById(document.id)
            } else {
                // Fallback: just remove from index if file can't be moved
                documentRepository.deleteById(document.id)
            }
        }
    }

    /**
     * Rename a document: renames the underlying file on disk, then updates the
     * index. The original extension is preserved when the new name omits one.
     * File I/O happens on the IO dispatcher — never on the main thread.
     */
    fun rename(document: PDFDocument, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed == document.fileName) return

        // SECURITY (CWE-22): Sanitize user-provided filename to prevent path traversal.
        val sanitized = SafePath.sanitizeFileName(trimmed).ifBlank { document.fileName }

        val oldExtension = document.fileName.substringAfterLast('.', "")
        val newExtension = sanitized.substringAfterLast('.', "")
        val finalName = if (oldExtension.isNotEmpty() && newExtension.isEmpty()) {
            "$sanitized.$oldExtension"
        } else {
            sanitized
        }

        viewModelScope.launch {
            val renamed = withContext(Dispatchers.IO) {
                val source = java.io.File(document.path)
                val parent = source.parentFile
                if (parent == null || !source.exists()) return@withContext false
                val target = java.io.File(parent, finalName)

                // SECURITY: Verify the target path is within the parent directory.
                if (!SafePath.isPathWithin(parent, target.absolutePath)) {
                    android.util.Log.w("FileListVM", "Path traversal blocked: $finalName")
                    return@withContext false
                }

                if (target.exists()) return@withContext false
                source.renameTo(target)
            }
            if (renamed) {
                val newPath = java.io.File(document.path).parentFile
                    ?.resolve(finalName)?.absolutePath ?: document.path
                try {
                    // Defend against the FileObserver inserting the new path
                    // between the file move and this DB update (ordering race).
                    documentRepository.getByPath(newPath)?.let { existing ->
                        if (existing.id != document.id) documentRepository.deleteById(existing.id)
                    }
                    documentRepository.update(document.copy(path = newPath, fileName = finalName))
                    // Deterministic post-check: the observer may have inserted
                    // the new path after the pre-check above — remove any row
                    // at the target path other than the one just updated.
                    documentRepository.deleteByPathExcept(newPath, document.id)
                } catch (t: Exception) {
                    // Roll the file back so disk and index stay consistent.
                    withContext(Dispatchers.IO) {
                        java.io.File(newPath).renameTo(java.io.File(document.path))
                    }
                }
            }
        }
    }

    /** Permanently delete expired trash files and entries. */
    private fun purgeExpiredTrash() {
        viewModelScope.launch {
            val expired = trashRepository.getExpiredTrash()
            withContext(Dispatchers.IO) {
                for (entry in expired) {
                    java.io.File(entry.trashPath).delete()
                }
            }
            trashRepository.purgeExpiredTrash()
        }
    }

    override fun onCleared() {
        super.onCleared()
        indexer.stopWatching()
    }
}
