package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.indexer.PDFFileIndexer
import com.pdfallrounder.app.data.local.db.TrashEntity
import com.pdfallrounder.app.data.repository.PDFRepository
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

    private val repository: PDFRepository by lazy {
        val app = getApplication<PDFAllRounderApp>()
        PDFRepository(app.database.pdfDao(), app.database.bookmarkDao(), app.database.trashDao())
    }
    private val indexer: PDFFileIndexer by lazy {
        PDFFileIndexer(repository, viewModelScope)
    }

    /** Reactive document list from Room. */
    val documents: StateFlow<List<PDFDocument>> = repository.allDocumentsFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Whether the app has full storage access permission. */
    private val _storagePermissionGranted = MutableStateFlow(false)
    val storagePermissionGranted: StateFlow<Boolean> = _storagePermissionGranted.asStateFlow()

    /** Whether the initial file scan is running. */
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    /** Reactive list of favorites from Room. */
    val favorites: StateFlow<List<PDFDocument>> = repository.favoritesFlow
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
            repository.toggleFavorite(document.id)
        }
    }

    /** Update the search query — filters are applied by the DAO query. */
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /** Mark a document as recently opened. */
    fun markOpened(document: PDFDocument) {
        viewModelScope.launch {
            repository.updateLastOpened(document.id)
        }
    }

    /** Move a document to the recycle bin (moves file to .trash, removes from index). */
    fun moveToTrash(document: PDFDocument) {
        viewModelScope.launch {
            val trashDir = java.io.File(getApplication<Application>().filesDir, ".trash")
            val trashFile = java.io.File(trashDir, "${System.currentTimeMillis()}_${document.fileName}")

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
                repository.addToTrash(
                    TrashEntity(
                        originalPath = document.path,
                        trashPath = trashFile.absolutePath,
                        fileName = document.fileName,
                        fileSizeBytes = document.fileSizeBytes
                    )
                )
                repository.deleteById(document.id)
            } else {
                // Fallback: just remove from index if file can't be moved
                repository.deleteById(document.id)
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

        val oldExtension = document.fileName.substringAfterLast('.', "")
        val newExtension = trimmed.substringAfterLast('.', "")
        val finalName = if (oldExtension.isNotEmpty() && newExtension.isEmpty()) {
            "$trimmed.$oldExtension"
        } else {
            trimmed
        }

        viewModelScope.launch {
            val renamed = withContext(Dispatchers.IO) {
                val source = java.io.File(document.path)
                val parent = source.parentFile
                if (parent == null || !source.exists()) return@withContext false
                val target = java.io.File(parent, finalName)
                if (target.exists()) return@withContext false
                source.renameTo(target)
            }
            if (renamed) {
                val newPath = java.io.File(document.path).parentFile
                    ?.resolve(finalName)?.absolutePath ?: document.path
                try {
                    // Defend against the FileObserver inserting the new path
                    // between the file move and this DB update (ordering race).
                    repository.getByPath(newPath)?.let { existing ->
                        if (existing.id != document.id) repository.deleteById(existing.id)
                    }
                    repository.update(document.copy(path = newPath, fileName = finalName))
                    // Deterministic post-check: the observer may have inserted
                    // the new path after the pre-check above — remove any row
                    // at the target path other than the one just updated.
                    repository.deleteByPathExcept(newPath, document.id)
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
            val expired = repository.getExpiredTrash()
            withContext(Dispatchers.IO) {
                for (entry in expired) {
                    java.io.File(entry.trashPath).delete()
                }
            }
            repository.purgeExpiredTrash()
        }
    }

    override fun onCleared() {
        super.onCleared()
        indexer.stopWatching()
    }
}
