package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.core.pdf.PdfDocumentHandle
import com.pdfallrounder.app.data.repository.NativePdfRepository
import com.pdfallrounder.app.data.repository.NativePdfRepositoryImpl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface NativePdfUiState {
    data object Loading : NativePdfUiState
    data class Success(val pageCount: Int) : NativePdfUiState
    data class Error(val message: String) : NativePdfUiState
}

/**
 * Modern, thread-safe ViewModel for PDF viewing.
 * Demonstrates the use of [NativePdfRepository] with deterministic lifecycle cleanup.
 */
class NativePdfViewerViewModel(
    private val repository: NativePdfRepository = NativePdfRepositoryImpl()
) : ViewModel() {

    private val _uiState = MutableStateFlow<NativePdfUiState>(NativePdfUiState.Loading)
    val uiState: StateFlow<NativePdfUiState> = _uiState.asStateFlow()

    private var activeDocument: PdfDocumentHandle? = null

    fun loadPdf(filePath: String, password: String? = null) {
        viewModelScope.launch {
            _uiState.value = NativePdfUiState.Loading
            repository.loadDocument(filePath, password)
                .onSuccess { docHandle ->
                    activeDocument?.close() // Close any prior open document
                    activeDocument = docHandle
                    val count = docHandle.getPageCount()
                    _uiState.value = NativePdfUiState.Success(pageCount = count)
                }
                .onFailure { error ->
                    _uiState.value = NativePdfUiState.Error(error.localizedMessage ?: "Unknown error")
                }
        }
    }

    suspend fun renderPageBitmap(pageIndex: Int, width: Int, height: Int): Bitmap? {
        return activeDocument?.renderPage(pageIndex, width, height)?.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        // Deterministic destruction on ViewModel lifecycle end
        activeDocument?.close()
        activeDocument = null
    }
}
