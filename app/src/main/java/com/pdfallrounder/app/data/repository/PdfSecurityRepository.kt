package com.pdfallrounder.app.data.repository

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

interface PdfSecurityRepository {
    suspend fun lockPdf(inputPath: String, password: String, outputPath: String): Result<String>
    suspend fun unlockPdf(inputPath: String, password: String, outputPath: String): Result<String>
}

/**
 * Password protection using PdfBox-Android (Apache License 2.0) and the standard PDF
 * security handler with AES-256 (PDF 2.0 / ISO 32000-2, revision 6).
 *
 * Safety: output is written to a temporary file, reopened and checked (page count and
 * password behaviour), and only then moved over [outputPath]. The input is never modified.
 * Passwords are never logged.
 */
@Singleton
class PdfSecurityRepositoryImpl @Inject constructor() : PdfSecurityRepository {

    override suspend fun lockPdf(inputPath: String, password: String, outputPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            if (password.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Password must not be empty"))
            val output = File(outputPath)
            val tmp = File(output.parentFile, output.name + ".part")
            try {
                val pages = PDDocument.load(File(inputPath)).use { doc ->
                    if (doc.isEncrypted) throw IOException("This PDF is already password protected")
                    // Same rights as before: printing allowed, other changes restricted.
                    val perms = AccessPermission().apply {
                        setCanPrint(true)
                        setCanPrintFaithful(true)
                        setCanModify(false)
                        setCanModifyAnnotations(false)
                        setCanFillInForm(false)
                        setCanAssembleDocument(false)
                        setCanExtractContent(false)
                        setCanExtractForAccessibility(true) // keep screen readers working
                    }
                    val policy = StandardProtectionPolicy(password, password, perms).apply {
                        encryptionKeyLength = 256
                    }
                    doc.protect(policy)
                    doc.save(tmp)
                    doc.numberOfPages
                }
                // Verify: must need the password, and must open with it.
                val needsPassword = try { PDDocument.load(tmp).use { false } } catch (e: InvalidPasswordException) { true }
                if (!needsPassword) throw IOException("Encryption verification failed")
                PDDocument.load(tmp, password).use { if (it.numberOfPages != pages) throw IOException("Page count changed") }
                replace(tmp, output)
                Result.success(outputPath)
            } catch (e: Exception) {
                tmp.delete()
                Result.failure(e)
            }
        }

    override suspend fun unlockPdf(inputPath: String, password: String, outputPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            val output = File(outputPath)
            val tmp = File(output.parentFile, output.name + ".part")
            try {
                val pages = try {
                    PDDocument.load(File(inputPath), password).use { doc ->
                        doc.isAllSecurityToBeRemoved = true
                        doc.save(tmp)
                        doc.numberOfPages
                    }
                } catch (e: InvalidPasswordException) {
                    throw IOException("Incorrect password", e)
                }
                PDDocument.load(tmp).use { if (it.isEncrypted || it.numberOfPages != pages) throw IOException("Unlock verification failed") }
                replace(tmp, output)
                Result.success(outputPath)
            } catch (e: Exception) {
                tmp.delete()
                Result.failure(e)
            }
        }

    private fun replace(tmp: File, output: File) {
        if (output.exists() && !output.delete()) throw IOException("Cannot replace ${output.name}")
        if (!tmp.renameTo(output)) {
            tmp.copyTo(output, overwrite = true)
            tmp.delete()
        }
    }
}
