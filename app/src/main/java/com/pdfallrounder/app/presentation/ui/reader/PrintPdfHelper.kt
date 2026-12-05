package com.pdfallrounder.app.presentation.ui.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Helper to print/share PDF documents.
 * Opens the PDF with a system viewer that has built-in print support.
 */
object PrintPdfHelper {

    /**
     * Open the PDF in a system viewer with print intent.
     * Most system PDF viewers (Google PDF viewer, etc.) have built-in print support.
     */
    fun printPdf(context: Context, filePath: String, fileName: String) {
        val file = File(filePath)
        if (!file.exists()) return

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(intent, "Open with").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(chooser)
        } catch (_: Exception) {
            // No app can handle PDF
        }
    }
}
