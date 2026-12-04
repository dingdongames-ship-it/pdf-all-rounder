package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge

/** Every tool opens its input through here. Returns a PDFium document handle the caller must close. */
object PdfOpen {
    fun open(input: StagedInput): Long {
        val password = input.password
        val handle = openRaw(input.file.absolutePath, password)
        if (handle != 0L) return handle
        throw if (NativePdfBridge.nativeGetLastError() == NativePdfBridge.ERR_PASSWORD) {
            // No password supplied means the user still has to enter one; a supplied one was wrong.
            ToolUserException(
                if (password == null) R.string.tool_enter_password else R.string.tool_error_wrong_password,
            )
        } else {
            ToolUserException(R.string.tool_error_not_pdf)
        }
    }

    /** The one native open path shared by [open] and [PdfPasswordProbe]. Returns 0 on failure. */
    internal fun openRaw(path: String, password: String?): Long =
        if (password != null) {
            NativePdfBridge.nativeOpenDocWithPassword(path, password)
        } else {
            NativePdfBridge.nativeOpenDocument(path)
        }
}
