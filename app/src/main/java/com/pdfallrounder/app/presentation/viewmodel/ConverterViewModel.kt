package com.pdfallrounder.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.data.document.ImageToPdfConverter
import com.pdfallrounder.app.data.document.TextToPdfConverter
import com.pdfallrounder.app.presentation.InAppReviewManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConverterViewModel : ViewModel() {

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _resultPath = MutableStateFlow<String?>(null)
    val resultPath: StateFlow<String?> = _resultPath.asStateFlow()

    fun convertImages(imagePaths: List<String>, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            val success = withContext(Dispatchers.IO) {
                ImageToPdfConverter.convert(imagePaths, outputPath)
            }
            if (success) {
                _resultPath.value = outputPath
                InAppReviewManager.maybeLaunchReview()
            }
            _isProcessing.value = false
        }
    }

    fun convertText(text: String, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            val success = withContext(Dispatchers.IO) {
                TextToPdfConverter.convert(text, outputPath)
            }
            if (success) {
                _resultPath.value = outputPath
                InAppReviewManager.maybeLaunchReview()
            }
            _isProcessing.value = false
        }
    }

    fun reset() {
        _resultPath.value = null
        _isProcessing.value = false
    }
}
