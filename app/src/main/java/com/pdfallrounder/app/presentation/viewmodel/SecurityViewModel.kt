package com.pdfallrounder.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itextpdf.text.pdf.PdfReader
import com.itextpdf.text.pdf.PdfStamper
import com.itextpdf.text.pdf.PdfWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class SecurityViewModel : ViewModel() {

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
            val success = withContext(Dispatchers.IO) {
                try {
                    val reader = PdfReader(inputPath)
                    val stamper = PdfStamper(reader, FileOutputStream(outputPath))
                    stamper.setEncryption(
                        password.toByteArray(),
                        password.toByteArray(),
                        PdfWriter.ALLOW_PRINTING,
                        PdfWriter.ENCRYPTION_AES_256
                    )
                    stamper.close()
                    reader.close()
                    true
                } catch (e: Exception) {
                    _error.value = "Failed to lock: ${e.message}"
                    false
                }
            }
            if (success) _resultPath.value = outputPath
            _isProcessing.value = false
        }
    }

    fun unlockPdf(inputPath: String, password: String, outputPath: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _error.value = null
            val success = withContext(Dispatchers.IO) {
                try {
                    val reader = PdfReader(inputPath, password.toByteArray())
                    val stamper = PdfStamper(reader, FileOutputStream(outputPath))
                    stamper.close()
                    reader.close()
                    true
                } catch (e: Exception) {
                    _error.value = "Failed to unlock: Invalid password or file error."
                    false
                }
            }
            if (success) _resultPath.value = outputPath
            _isProcessing.value = false
        }
    }

    fun reset() {
        _resultPath.value = null
        _error.value = null
        _isProcessing.value = false
    }
}
