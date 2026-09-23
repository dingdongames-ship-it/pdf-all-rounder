package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.local.db.TrashEntity
import com.pdfallrounder.app.data.repository.ITrashRepository
import com.pdfallrounder.app.data.repository.TrashRepositoryImpl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class TrashBinViewModel(application: Application) : AndroidViewModel(application) {

    private val trashRepository: ITrashRepository by lazy {
        val app = getApplication<PDFAllRounderApp>()
        TrashRepositoryImpl(app.database.trashDao())
    }

    val trashItems: StateFlow<List<TrashEntity>> = trashRepository.allTrashFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val trashCount: StateFlow<Int> = trashItems
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    /** Restore a file from the trash back to its original location. */
    fun restoreItem(item: TrashEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val trashFile = File(item.trashPath)
                val originalFile = File(item.originalPath)

                // Ensure parent directory exists
                originalFile.parentFile?.mkdirs()

                // renameTo fails across filesystems (internal filesDir → external
                // storage), so copy back then delete the trash copy instead.
                val restored = try {
                    trashFile.copyTo(originalFile, overwrite = true)
                    trashFile.delete()
                } catch (t: Exception) {
                    false
                }
                if (restored) {
                    trashRepository.removeFromTrash(item.id)
                } else {
                    // If restore fails (e.g., original location no longer valid),
                    // keep in trash and log the issue
                    android.util.Log.w("TrashBinVM", "Failed to restore ${item.fileName}")
                }
            }
        }
    }

    /** Permanently delete a trashed file. */
    fun permanentlyDelete(id: Long) {
        viewModelScope.launch {
            val item = trashRepository.getTrashById(id)
            if (item != null) {
                withContext(Dispatchers.IO) {
                    File(item.trashPath).delete()
                }
                trashRepository.removeFromTrash(id)
            }
        }
    }

    /** Restore multiple items from the trash. */
    fun restoreItems(items: List<TrashEntity>) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (item in items) {
                    val trashFile = File(item.trashPath)
                    val originalFile = File(item.originalPath)
                    originalFile.parentFile?.mkdirs()
                    val restored = try {
                        trashFile.copyTo(originalFile, overwrite = true)
                        trashFile.delete()
                    } catch (t: Exception) {
                        false
                    }
                    if (restored) {
                        trashRepository.removeFromTrash(item.id)
                    } else {
                        android.util.Log.w("TrashBinVM", "Failed to restore ${item.fileName}")
                    }
                }
            }
        }
    }

    /** Permanently delete multiple items from trash. */
    fun permanentlyDeleteAll(ids: List<Long>) {
        viewModelScope.launch {
            val items = trashRepository.getByIds(ids)
            withContext(Dispatchers.IO) {
                for (item in items) {
                    File(item.trashPath).delete()
                }
            }
            trashRepository.removeByIds(ids)
        }
    }

    /** Empty the entire recycle bin. */
    fun emptyTrash() {
        viewModelScope.launch {
            val all = trashRepository.getAllTrash()
            withContext(Dispatchers.IO) {
                for (item in all) {
                    File(item.trashPath).delete()
                }
            }
            for (item in all) {
                trashRepository.removeFromTrash(item.id)
            }
        }
    }
}
