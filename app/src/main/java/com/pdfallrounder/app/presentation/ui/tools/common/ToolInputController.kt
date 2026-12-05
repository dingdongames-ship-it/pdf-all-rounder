package com.pdfallrounder.app.presentation.ui.tools.common

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.pdfallrounder.app.R
import com.pdfallrounder.app.data.tools.PdfOpen
import com.pdfallrounder.app.data.tools.StagedInput
import com.pdfallrounder.app.data.tools.ToolErrors
import com.pdfallrounder.app.data.tools.ToolInputStager
import com.pdfallrounder.app.data.tools.ToolUserException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The file a tool screen is working on: staging the picked document, asking for its password
 * until the right one is given, reporting a file that can't be opened, and deleting the staged
 * copy when the screen is done with it.
 *
 * @param check null when the input opens, else the message to show (see [PdfOpen.check]).
 */
@Stable
class ToolInputController(
    private val stage: suspend (Uri, String) -> File,
    private val check: suspend (StagedInput) -> Int?,
    private val deleteFile: (File) -> Unit = { f -> CoroutineScope(Dispatchers.IO).launch { f.delete() } },
) {
    var picked by mutableStateOf<StagedInput?>(null)
        private set
    var needsPassword by mutableStateOf(false)
        private set

    /** The last password entered was wrong; the password dialog says so. */
    var wrongPassword by mutableStateOf(false)
        private set

    /** A file that could not be staged or opened; shown instead of the tool's options. */
    var errorRes by mutableStateOf<Int?>(null)
        private set

    suspend fun pick(uri: Uri, displayName: String) {
        clear()
        val file = ToolErrors.catching { stage(uri, displayName) }.getOrElse {
            // Whatever went wrong reading the picked document, it is not a PDF we can use.
            errorRes = (it as? ToolUserException)?.userMessageRes ?: R.string.tool_error_not_pdf
            return
        }
        val input = StagedInput(file, displayName, null)
        // Known before the file is shown, so the options never try to open a locked file.
        when (val res = checkOrNotPdf(input)) {
            null -> picked = input
            R.string.tool_enter_password -> {
                needsPassword = true
                picked = input
            }
            else -> {
                deleteFile(file)
                errorRes = res
            }
        }
    }

    /** Checks [password] before using it; a wrong one keeps the dialog up with a message. */
    suspend fun enterPassword(password: String) {
        val current = picked ?: return
        val withPassword = current.copy(password = password)
        when (val res = checkOrNotPdf(withPassword)) {
            null -> {
                picked = withPassword
                needsPassword = false
                wrongPassword = false
            }
            R.string.tool_enter_password, R.string.tool_error_wrong_password -> wrongPassword = true
            else -> {
                clear()
                errorRes = res
            }
        }
    }

    /**
     * Opening the file failed later on (a preview, a scan or the tool run). A password problem
     * asks for the password again; anything else is shown as an error.
     */
    fun reportOpenFailure(res: Int) {
        val current = picked
        if (ToolErrors.isPasswordMessage(res) && current != null) {
            needsPassword = true
            wrongPassword = res == R.string.tool_error_wrong_password || current.password != null
            picked = current.copy(password = null)
        } else {
            errorRes = res
        }
    }

    /** Hides the error and forgets the file, so the user can pick another one. */
    fun dismissError() {
        clear()
    }

    /** Forgets the picked file and deletes its staged copy. */
    fun clear() {
        picked?.file?.let(deleteFile)
        picked = null
        needsPassword = false
        wrongPassword = false
        errorRes = null
    }

    private suspend fun checkOrNotPdf(input: StagedInput): Int? =
        ToolErrors.catching { check(input) }.getOrElse { R.string.tool_error_not_pdf }
}

@Composable
fun rememberToolInputController(): ToolInputController {
    val context = LocalContext.current.applicationContext
    return remember {
        ToolInputController(
            stage = { uri, name -> ToolInputStager(context).stage(uri, name) },
            check = { input -> withContext(Dispatchers.IO) { PdfOpen.check(input) } },
        )
    }
}
