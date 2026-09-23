package com.pdfallrounder.app.data.repository

import com.pdfallrounder.app.core.nativebridge.NativePdfBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface PdfMergeSplitRepository {
    suspend fun mergeDocuments(sourcePaths: List<String>, outputPath: String): Result<String>
    suspend fun splitDocument(sourcePath: String, pageRanges: List<IntArray>, outputPaths: List<String>): Result<List<String>>
    suspend fun getPageCount(path: String): Result<Int>
}

@Singleton
class PdfMergeSplitRepositoryImpl @Inject constructor() : PdfMergeSplitRepository {

    override suspend fun mergeDocuments(sourcePaths: List<String>, outputPath: String): Result<String> =
        withContext(Dispatchers.IO) {
            val success = NativePdfBridge.nativeMergeDocuments(sourcePaths.toTypedArray(), outputPath)
            if (success) Result.success(outputPath)
            else Result.failure(RuntimeException("Merge failed"))
        }

    override suspend fun splitDocument(
        sourcePath: String,
        pageRanges: List<IntArray>,
        outputPaths: List<String>
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val handle = NativePdfBridge.nativeOpenDocument(sourcePath)
        if (handle == 0L) return@withContext Result.failure(RuntimeException("Failed to open source document"))

        try {
            val results = mutableListOf<String>()
            for (i in pageRanges.indices) {
                val success = NativePdfBridge.nativeExportPages(handle, pageRanges[i], outputPaths[i])
                if (success) results.add(outputPaths[i])
                else return@withContext Result.failure(RuntimeException("Failed to export page range ${i + 1}"))
            }
            Result.success(results)
        } finally {
            NativePdfBridge.nativeCloseDocument(handle)
        }
    }

    override suspend fun getPageCount(path: String): Result<Int> = withContext(Dispatchers.IO) {
        val handle = NativePdfBridge.nativeOpenDocument(path)
        if (handle == 0L) return@withContext Result.failure(RuntimeException("Failed to open document"))
        
        try {
            val count = NativePdfBridge.nativeGetPageCount(handle)
            Result.success(count)
        } finally {
            NativePdfBridge.nativeCloseDocument(handle)
        }
    }
}
