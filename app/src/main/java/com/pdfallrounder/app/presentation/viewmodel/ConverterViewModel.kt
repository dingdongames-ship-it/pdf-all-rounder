package com.pdfallrounder.app.presentation.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.data.repository.PdfConverterRepository
import com.pdfallrounder.app.data.repository.PdfConverterRepositoryImpl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Robust ViewModel for PDF Conversion following Clean Architecture.
 */
class ConverterViewModel(
    private val repository: PdfConverterRepository = PdfConverterRepositoryImpl()
) : ViewModel() {

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _resultPath = MutableStateFlow<String?>(null)
    val resultPath: StateFlow<String?> = _resultPath.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun convertImages(imagePaths: List<String>, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _error.value = null
            
            try {
                val bitmaps = withContext(Dispatchers.IO) {
                    imagePaths.mapNotNull { path ->
                        BitmapFactory.decodeFile(path)
                    }
                }
                
                if (bitmaps.isEmpty()) {
                    _error.value = "No valid images selected"
                    _isProcessing.value = false
                    return@launch
                }

                repository.imagesToPdf(bitmaps, outputPath)
                    .onSuccess { path ->
                        _resultPath.value = path
                    }
                    .onFailure { e ->
                        _error.value = "Failed to convert images: ${e.localizedMessage}"
                    }
            } catch (e: Exception) {
                _error.value = "Error loading images: ${e.localizedMessage}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun imagesToPdf(bitmaps: List<Bitmap>, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _error.value = null
            
            repository.imagesToPdf(bitmaps, outputPath)
                .onSuccess { path ->
                    _resultPath.value = path
                }
                .onFailure { e ->
                    _error.value = "Failed to convert images: ${e.localizedMessage}"
                }
            
            _isProcessing.value = false
        }
    }

    fun convertText(text: String, outputPath: String) {
        textToPdf(text, outputPath)
    }

    fun textToPdf(text: String, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _error.value = null
            
            repository.textToPdf(text, outputPath)
                .onSuccess { path ->
                    _resultPath.value = path
                }
                .onFailure { e ->
                    _error.value = "Failed to convert text: ${e.localizedMessage}"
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
