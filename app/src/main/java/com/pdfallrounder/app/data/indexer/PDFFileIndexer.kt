package com.pdfallrounder.app.data.indexer

import android.os.Environment
import android.os.FileObserver
import com.pdfallrounder.app.data.repository.IDocumentRepository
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
    private val repository: IDocumentRepository,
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
        val existingPaths = repository.getAll().mapTo(mutableSetOf()) { it.path }
        val batch = mutableListOf<PDFDocument>()
        suspend fun flush() {
            if (batch.isNotEmpty()) {
                repository.insertAll(batch.toList())
                batch.clear()
            }
        }
        var publishedFirst = false
        for (root in roots) {
            coroutineContext.ensureActive()
            walkAndCollect(root, onDocument = { document ->
                if (existingPaths.add(document.path)) {
                    batch.add(document)
                    if (!publishedFirst || batch.size >= 50) {
                        flush()
                        publishedFirst = true
                    }
                }
            })
            flush()
        }
        // A storage scan can be incomplete (permissions, unavailable volumes,
        // hidden folders). Never delete indexed documents merely because the
        // traversal did not encounter them; imported files may be app-private.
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
            @Suppress("DEPRECATION")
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

    private suspend fun walkAndCollect(dir: File, onDocument: suspend (PDFDocument) -> Unit, depth: Int = 0) {
        // Safety limit: prevent hangs on deeply nested directory trees (e.g. symlinks).
        if (depth > 20) return

        val files = try {
            dir.listFiles()
        } catch (_: SecurityException) {
            null
        } ?: return

        for (file in files) {
            coroutineContext.ensureActive()
            if (file.isDirectory) {
                // Skip hidden dirs, common non-PDF directories, and symlinks
                if (!file.name.startsWith(".") &&
                    file.name != "cache" &&
                    file.name != "code_cache" &&
                    !file.isSymlink()
                ) {
                    walkAndCollect(file, onDocument, depth + 1)
                }
            } else if (DocumentType.isSupportedExtension(file.extension)) {
                onDocument(
                    PDFDocument(
                        path = file.absolutePath,
                        fileName = file.name,
                        fileSizeBytes = file.length()
                    )
                )
            }
        }
    }

    /** Check if a file is a symlink (prevents infinite recursion on circular links). */
    private fun File.isSymlink(): Boolean {
        return try {
            val canonicalPath = canonicalPath
            val parentCanonicalPath = parentFile?.canonicalPath ?: return false
            canonicalPath != parentCanonicalPath + "/" + name
        } catch (_: Exception) {
            true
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
