package com.pdfallrounder.app.data.tools

import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import java.io.File

/** Tells the UI whether a PDF must be unlocked before a tool can read it. */
object PdfPasswordProbe {
    fun needsPassword(file: File): Boolean {
        val handle = PdfOpen.openRaw(file.absolutePath, null)
        if (handle != 0L) {
            NativePdfBridge.nativeCloseDocument(handle)
            return false
        }
        return NativePdfBridge.nativeGetLastError() == NativePdfBridge.ERR_PASSWORD
    }
}
