package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.core.pdf.PdfDocumentHandle
import com.pdfallrounder.app.core.pdf.PdfiumEngine

interface NativePdfRepository {
    suspend fun loadDocument(filePath: String, password: String? = null): Result<PdfDocumentHandle>
}

class NativePdfRepositoryImpl(
    private val engine: PdfiumEngine = PdfiumEngine()
) : NativePdfRepository {
    override suspend fun loadDocument(filePath: String, password: String?): Result<PdfDocumentHandle> {
        return engine.openDocument(filePath, password)
    }
}
