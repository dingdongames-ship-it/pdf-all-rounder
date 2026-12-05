package com.pdfallrounder.app.data.tools

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File

/** Re-protects a tool's output with the password the input needed, so a locked file stays locked. */
object PasswordCarrier {
    fun reapply(output: File, password: String?) {
        if (password == null) return
        ToolOutputWriter.writeAtomically(output) { tmp ->
            // Outputs saved by PDFium (Flatten, Crop) keep the input's encryption, so this load
            // needs the password too; for an unencrypted output it is ignored.
            PDDocument.load(output, password).use { doc ->
                val policy = StandardProtectionPolicy(password, password, AccessPermission()).apply {
                    encryptionKeyLength = 256
                }
                doc.protect(policy)
                doc.save(tmp)
            }
        }
    }
}
