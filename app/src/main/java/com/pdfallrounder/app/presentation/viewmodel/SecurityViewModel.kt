package com.pdfallrounder.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.data.repository.PdfSecurityRepository
import com.pdfallrounder.app.data.repository.PdfSecurityRepositoryImpl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Enhanced Security ViewModel following Clean Architecture.
 */
class SecurityViewModel(
    private val repository: PdfSecurityRepository = PdfSecurityRepositoryImpl()
) : ViewModel() {

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _resultPath = MutableStateFlow<String?>(null)
    val resultPath: StateFlow<String?> = _resultPath.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun lockPdf(inputPath: String, password: String, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _error.value = null
            
            repository.lockPdf(inputPath, password, outputPath)
                .onSuccess { path ->
                    _resultPath.value = path
                }
                .onFailure { e ->
                    _error.value = "Failed to lock: ${e.localizedMessage}"
                }
            
            _isProcessing.value = false
        }
    }

    fun unlockPdf(inputPath: String, password: String, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _error.value = null
            
            repository.unlockPdf(inputPath, password, outputPath)
                .onSuccess { path ->
                    _resultPath.value = path
                }
                .onFailure { e ->
                    _error.value = "Failed to unlock: Invalid password or file error."
                }
            
            _isProcessing.value = false
        }
    }

    fun reset() {
        _resultPath.value = null
        _error.value = null
        _isProcessing.value = false
    }
}
