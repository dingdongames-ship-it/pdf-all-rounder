package com.pdfallrounder.app.presentation.security

import android.content.Context
import android.util.Log
import com.pdfallrounder.app.PDFAllRounderApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Google Play compliance: In-app data deletion mechanism.
 *
 * Required by Google Play Developer Policy § User Data:
 * "Apps that collect personal data must provide an in-app option
 * to delete the data, in addition to any account-based deletion."
 *
 * This manager provides a one-tap "Delete All My Data" option
 * accessible from Settings → Privacy → Delete My Data.
 */
object DataDeletionManager {

    private const val TAG = "DataDeletion"

    /**
     * Result of a data deletion operation.
     */
    data class DeletionResult(
        val success: Boolean,
        val deletedItems: List<String>,
        val errors: List<String>
    )

    /**
     * Delete ALL user data from the app:
     * - Room database (documents, bookmarks, trash)
     * - DataStore preferences (theme, settings, premium state)
     * - Imported files
     * - Cache files (extracted images, auto-saves, etc.)
     * - Signature cache
     * - Thumbnail cache
     *
     * Does NOT delete:
     * - Original PDF files on external storage (user's own files)
     * - App installation files
     *
     * @return [DeletionResult] with details of what was deleted.
     */
    suspend fun deleteAllUserData(context: Context): DeletionResult = withContext(Dispatchers.IO) {
        val deleted = mutableListOf<String>()
        val errors = mutableListOf<String>()

        try {
            // 1. Clear Room database
            try {
                val db = PDFAllRounderApp.instance.database
                db.clearAllTables()
                deleted.add("Database (documents, bookmarks, trash)")
            } catch (e: Exception) {
                errors.add("Database: ${e.message}")
                Log.e(TAG, "Failed to clear database", e)
            }

            // 2. Clear DataStore preferences
            try {
                val prefsDir = File(context.filesDir, "datastore")
                if (prefsDir.exists()) {
                    prefsDir.listFiles()?.forEach { it.delete() }
                }
                deleted.add("Preferences (theme, settings, premium state)")
            } catch (e: Exception) {
                errors.add("Preferences: ${e.message}")
                Log.e(TAG, "Failed to clear preferences", e)
            }

            // 3. Clear imported files
            try {
                val importedDir = File(context.filesDir, "imported")
                if (importedDir.exists()) {
                    val count = importedDir.listFiles()?.size ?: 0
                    importedDir.deleteRecursively()
                    deleted.add("Imported files ($count files)")
                }
            } catch (e: Exception) {
                errors.add("Imported files: ${e.message}")
                Log.e(TAG, "Failed to clear imported files", e)
            }

            // 4. Clear cache (auto-saves, extracted images, etc.)
            try {
                val cacheDir = context.cacheDir
                val cacheSize = cacheDir.walkTopDown().sumOf { it.length() }
                cacheDir.listFiles()?.forEach { file ->
                    if (file.isDirectory) file.deleteRecursively() else file.delete()
                }
                deleted.add("Cache (${formatBytes(cacheSize)})")
            } catch (e: Exception) {
                errors.add("Cache: ${e.message}")
                Log.e(TAG, "Failed to clear cache", e)
            }

            // 5. Clear external cache
            try {
                context.externalCacheDir?.let { extCache ->
                    extCache.listFiles()?.forEach { file ->
                        if (file.isDirectory) file.deleteRecursively() else file.delete()
                    }
                    deleted.add("External cache")
                }
            } catch (e: Exception) {
                errors.add("External cache: ${e.message}")
                Log.e(TAG, "Failed to clear external cache", e)
            }

            // 6. Clear trash
            try {
                val trashDir = File(context.filesDir, ".trash")
                if (trashDir.exists()) {
                    val count = trashDir.listFiles()?.size ?: 0
                    trashDir.deleteRecursively()
                    deleted.add("Trash bin ($count files)")
                }
            } catch (e: Exception) {
                errors.add("Trash: ${e.message}")
                Log.e(TAG, "Failed to clear trash", e)
            }

            // 7. Clear clipboard
            try {
                com.pdfallrounder.app.presentation.security.ClipboardHelper.clearClipboard(context)
                deleted.add("Clipboard")
            } catch (e: Exception) {
                errors.add("Clipboard: ${e.message}")
            }

            // 8. Clear file history
            try {
                val historyDir = File(context.filesDir, "file-history")
                if (historyDir.exists()) {
                    historyDir.deleteRecursively()
                    deleted.add("File history")
                }
            } catch (e: Exception) {
                errors.add("File history: ${e.message}")
            }

            Log.i(TAG, "Data deletion completed: ${deleted.size} items deleted, ${errors.size} errors")
            DeletionResult(
                success = errors.isEmpty(),
                deletedItems = deleted,
                errors = errors
            )
        } catch (e: Exception) {
            Log.e(TAG, "Data deletion failed", e)
            DeletionResult(
                success = false,
                deletedItems = deleted,
                errors = errors + "Fatal: ${e.message}"
            )
        }
    }

    /**
     * Get an estimate of how much user data the app currently holds.
     */
    suspend fun estimateUserDataSize(context: Context): String = withContext(Dispatchers.IO) {
        var total = 0L

        // Database
        try {
            val dbFile = context.getDatabasePath("pdf_all_rounder.db")
            if (dbFile.exists()) total += dbFile.length()
        } catch (_: Exception) {}

        // Preferences
        try {
            val prefsDir = File(context.filesDir, "datastore")
            if (prefsDir.exists()) {
                total += prefsDir.walkTopDown().sumOf { it.length() }
            }
        } catch (_: Exception) {}

        // Imported files
        try {
            val importedDir = File(context.filesDir, "imported")
            if (importedDir.exists()) {
                total += importedDir.walkTopDown().sumOf { it.length() }
            }
        } catch (_: Exception) {}

        // Cache
        try {
            total += context.cacheDir.walkTopDown().sumOf { it.length() }
        } catch (_: Exception) {}

        formatBytes(total)
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        else -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
    }
}
