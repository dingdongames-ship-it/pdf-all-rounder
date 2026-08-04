package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.document.OfficeTextExtractor
import com.pdfallrounder.app.presentation.TTSEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * State for viewing a non-PDF document (Word / Excel / PPT / text).
 * Extracts the text content on [Dispatchers.IO], supports in-text search
 * with highlighting and read-aloud via [TTSEngine].
 */
class DocumentViewerViewModel(application: Application) : AndroidViewModel(application) {

    data class UiState(
        val text: String = "",
        val fileName: String = "",
        val isLoading: Boolean = false,
        val error: String? = null,
        val searchQuery: String = "",
        val matchCount: Int = 0
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val ttsEngine: TTSEngine? by lazy {
        if (PDFAllRounderApp.isReady) TTSEngine(PDFAllRounderApp.instance) else null
    }

    /** Chunks of the document currently being read aloud. */
    private var speakChunks: List<String> = emptyList()
    private var speakIndex = 0

    private var documentPath: String = ""

    /** Extract the document text in the background. */
    fun load(path: String) {
        documentPath = path
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                fileName = File(path).name,
                isLoading = true,
                error = null
            )
            val text = withContext(Dispatchers.IO) {
                OfficeTextExtractor.extractText(File(path))
            }
            if (text == null) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Unsupported or unreadable format.\nThe app reads PDF, DOCX, XLSX, PPTX and text files."
                )
            } else {
                _uiState.value = _uiState.value.copy(isLoading = false, text = text)
            }
        }
    }

    /** Update the search query and count matches (case-insensitive). */
    fun setSearchQuery(query: String) {
        val count = if (query.isNotBlank()) {
            Regex(Regex.escape(query), RegexOption.IGNORE_CASE).findAll(_uiState.value.text).count()
        } else 0
        _uiState.value = _uiState.value.copy(searchQuery = query, matchCount = count)
    }

    /** Read the whole document aloud. Android TTS truncates long utterances, so
     *  the text is split into chunk-sized pieces queued sequentially. */
    fun speak() {
        val text = _uiState.value.text
        if (text.isBlank()) return
        val engine = ttsEngine ?: return
        speakChunks = chunkText(text)
        speakIndex = 0
        _isSpeaking.value = true
        engine.onUtteranceCompleted = {
            speakIndex++
            if (speakIndex < speakChunks.size) {
                engine.speak(speakChunks[speakIndex])
            } else {
                _isSpeaking.value = false
            }
        }
        engine.speak(speakChunks.firstOrNull().orEmpty())
    }

    /** Stop read-aloud. */
    fun stopSpeaking() {
        ttsEngine?.stop()
        _isSpeaking.value = false
        speakChunks = emptyList()
    }

    /** Split [text] into paragraph-aligned chunks safe for a single TTS utterance.
     *  Paragraphs longer than [maxChars] are hard-split so no utterance is truncated. */
    private fun chunkText(text: String, maxChars: Int = 3800): List<String> {
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) {
                chunks.add(current.toString())
                current.setLength(0)
            }
        }
        for (paragraph in text.split("\n")) {
            if (paragraph.isEmpty()) continue
            if (paragraph.length > maxChars) {
                flush()
                paragraph.chunked(maxChars).forEach { chunks.add(it) }
                continue
            }
            if (current.isNotEmpty() && current.length + paragraph.length + 1 > maxChars) {
                flush()
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(paragraph)
        }
        flush()
        return chunks.ifEmpty { listOf(text) }
    }

    fun toggleSpeaking() {
        if (_isSpeaking.value) stopSpeaking() else speak()
    }

    override fun onCleared() {
        super.onCleared()
        ttsEngine?.shutdown()
    }
}
