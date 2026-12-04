package com.pdfallrounder.app.presentation.ui.tools.common

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.pdfallrounder.app.data.tools.PdfPasswordProbe
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolInputStager
import com.pdfallrounder.app.data.tools.ToolUserException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The file a tool screen is working on: staging the picked document, asking for its password,
 * and deleting the staged copy when the screen is done with it.
 */
@Stable
class ToolInputController(
    private val stage: suspend (Uri, String) -> File,
    private val probeNeedsPassword: suspend (File) -> Boolean,
) {
    var picked by mutableStateOf<StagedInput?>(null)
        private set
    var needsPassword by mutableStateOf(false)
        private set

    suspend fun pick(uri: Uri, displayName: String) {
        try {
            val file = stage(uri, displayName)
            // Known before the file is shown, so the options never try to open a locked file.
            needsPassword = probeNeedsPassword(file)
            replacePicked(StagedInput(file, displayName, null))
        } catch (_: ToolUserException) {
            // Staging failed; the picker stays up so the user can choose another file.
        }
    }

    fun enterPassword(password: String) {
        picked = picked?.copy(password = password)
        needsPassword = false
    }

    /** Forgets the picked file and deletes its staged copy. */
    fun clear() {
        replacePicked(null)
        needsPassword = false
    }

    private fun replacePicked(next: StagedInput?) {
        val old = picked?.file
        picked = next
        if (old != null && old != next?.file) CoroutineScope(Dispatchers.IO).launch { old.delete() }
    }
}

@Composable
fun rememberToolInputController(): ToolInputController {
    val context = LocalContext.current.applicationContext
    return remember {
        ToolInputController(
            stage = { uri, name -> ToolInputStager(context).stage(uri, name) },
            probeNeedsPassword = { file -> withContext(Dispatchers.IO) { PdfPasswordProbe.needsPassword(file) } },
        )
    }
}
