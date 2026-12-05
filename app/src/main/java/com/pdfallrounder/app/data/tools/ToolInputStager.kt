package com.pdfallrounder.app.data.tools

import android.content.Context
import android.net.Uri
import com.pdfallrounder.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** Copies a picked document into app cache so tools can work on a real file path. */
class ToolInputStager(private val context: Context) {

    private val dir get() = File(context.cacheDir, "tool-in")

    suspend fun stage(uri: Uri, displayName: String): File = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val target = File(dir, "${UUID.randomUUID()}.pdf")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw ToolUserException(R.string.tool_error_not_pdf)
            input.use { src -> target.outputStream().use { src.copyTo(it) } }
        } catch (e: Exception) {
            target.delete()
            if (e is ToolUserException || e is CancellationException) throw e
            throw ToolUserException(R.string.tool_error_not_pdf)
        }
        target
    }

    fun clear() {
        dir.deleteRecursively()
    }
}
