package com.pdfallrounder.app.data.repository

import com.itextpdf.text.pdf.PdfReader
import com.itextpdf.text.pdf.PdfStamper
import com.itextpdf.text.pdf.PdfWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

interface PdfSecurityRepository {
    suspend fun lockPdf(inputPath: String, password: String, outputPath: String): Result<String>
    suspend fun unlockPdf(inputPath: String, password: String, outputPath: String): Result<String>
}

@Singleton
class PdfSecurityRepositoryImpl @Inject constructor() : PdfSecurityRepository {

    override suspend fun lockPdf(inputPath: String, password: String, outputPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            var reader: PdfReader? = null
            var stamper: PdfStamper? = null
            try {
                reader = PdfReader(inputPath)
                stamper = PdfStamper(reader, FileOutputStream(outputPath))
                stamper.setEncryption(
                    password.toByteArray(),
                    password.toByteArray(),
                    PdfWriter.ALLOW_PRINTING,
                    PdfWriter.ENCRYPTION_AES_256
                )
                stamper.close()
                reader.close()
                Result.success(outputPath)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                try { stamper?.close() } catch (_: Exception) {}
                try { reader?.close() } catch (_: Exception) {}
            }
        }

    override suspend fun unlockPdf(inputPath: String, password: String, outputPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            var reader: PdfReader? = null
            var stamper: PdfStamper? = null
            try {
                reader = PdfReader(inputPath, password.toByteArray())
                stamper = PdfStamper(reader, FileOutputStream(outputPath))
                stamper.close()
                reader.close()
                Result.success(outputPath)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                try { stamper?.close() } catch (_: Exception) {}
                try { reader?.close() } catch (_: Exception) {}
            }
        }
}
