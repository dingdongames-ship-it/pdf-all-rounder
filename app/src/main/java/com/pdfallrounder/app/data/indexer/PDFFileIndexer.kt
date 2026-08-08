package com.pdfallrounder.app.data.indexer

import android.os.Environment
import android.os.FileObserver
import com.pdfallrounder.app.data.repository.PDFRepository
import com.pdfallrounder.app.domain.model.DocumentType
import com.pdfallrounder.app.domain.model.PDFDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Background file indexer that:
 * 1. Scans the filesystem for PDFs on initialisation (full scan).
 * 2. Registers [FileObserver] instances on storage roots to
 *    incrementally pick up new/deleted files.
 *
 * All I/O happens on [Dispatchers.IO].
 */
class PDFFileIndexer(
    private val repository: PDFRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {

    /** Whether a full scan has completed at least once. */
    @Volatile var isInitialScanComplete = false
        private set

    private val observers = mutableListOf<FileObserver>()

    // ── Public API ──

    /** Run a full scan of every storage volume. */
    suspend fun fullScan() = withContext(Dispatchers.IO) {
        val roots = listOfNotNull(
            Environment.getExternalStorageDirectory(),
            Environment.getDataDirectory()
        )
        val index = mutableListOf<PDFDocument>()

        for (root in roots) {
            coroutineContext.ensureActive()
            walkAndCollect(root, index)
        }

        // Remove stale entries not found on disk
        val current = index.map { it.path }.toSet()
        val existing = repository.getAll()
        val stale = existing.filter { it.path !in current }

        stale.forEach { repository.delete(it) }
        // Only insert paths that aren't already indexed — insertAll with an
        // auto-generated PK would otherwise duplicate every existing row.
        val existingPaths = existing.map { it.path }.toSet()
        repository.insertAll(index.filter { it.path !in existingPaths })
        isInitialScanComplete = true
    }

    /** Start FileObserver watchers on storage roots. */
    fun startWatching() {
        stopWatching()
        val roots = listOfNotNull(
            Environment.getExternalStorageDirectory(),
            Environment.getDataDirectory()
        )
        for (root in roots) {
            // String-path constructor is available since API 1 (the File-based one is API 29+).
            val observer = object : FileObserver(root.absolutePath, CREATE or MOVED_TO or DELETE) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == null) return
                    val file = File(root, path)
                    if (event and (CREATE or MOVED_TO) != 0 && DocumentType.isSupportedExtension(file.extension)) {
                        scope.launch { addDocument(file) }
                    } else if (event and DELETE != 0) {
                        scope.launch { removeDocument(file.absolutePath) }
                    }
                }
            }
            observer.startWatching()
            observers.add(observer)
        }
    }

    /** Stop all FileObserver watchers. */
    fun stopWatching() {
        observers.forEach { it.stopWatching() }
        observers.clear()
    }

    // ── Internals ──

    private fun walkAndCollect(dir: File, acc: MutableList<PDFDocument>) {
        val files = try {
            dir.listFiles()
        } catch (_: SecurityException) {
            null
        } ?: return

        for (file in files) {
            if (file.isDirectory) {
                // Skip hidden dirs and common non-PDF directories
                if (!file.name.startsWith(".") &&
                    file.name != "cache" &&
                    file.name != "code_cache"
                ) {
                    walkAndCollect(file, acc)
                }
            } else if (DocumentType.isSupportedExtension(file.extension)) {
                acc.add(
                    PDFDocument(
                        path = file.absolutePath,
                        fileName = file.name,
                        fileSizeBytes = file.length()
                    )
                )
            }
        }
    }

    private suspend fun addDocument(file: File) {
        // Skip if already indexed — a rename fires MOVED_TO for a path whose
        // row the rename flow already updated, and inserting would duplicate it.
        if (repository.getByPath(file.absolutePath) != null) return
        val doc = PDFDocument(
            path = file.absolutePath,
            fileName = file.name,
            fileSizeBytes = file.length()
        )
        repository.insert(doc)
    }

    private suspend fun removeDocument(path: String) {
        val existing = repository.getByPath(path)
        if (existing != null) {
            repository.deleteById(existing.id)
        }
    }
}
