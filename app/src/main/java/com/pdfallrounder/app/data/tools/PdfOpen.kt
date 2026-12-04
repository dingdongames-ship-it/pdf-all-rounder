package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.R
import com.pdfallrounder.app.core.nativebridge.NativePdfBridge

/** Every tool opens its input through here. Returns a PDFium document handle the caller must close. */
object PdfOpen {
    fun open(input: StagedInput): Long {
        val path = input.file.absolutePath
        val password = input.password
        val handle = if (password != null) {
            NativePdfBridge.nativeOpenDocWithPassword(path, password)
        } else {
            NativePdfBridge.nativeOpenDocument(path)
        }
        if (handle != 0L) return handle
        throw if (NativePdfBridge.nativeGetLastError() == NativePdfBridge.ERR_PASSWORD) {
            ToolUserException(R.string.tool_error_wrong_password)
        } else {
            ToolUserException(R.string.tool_error_not_pdf)
        }
    }
}
