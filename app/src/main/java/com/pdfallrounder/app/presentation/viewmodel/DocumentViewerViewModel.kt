package com.pdfallrounder.app.presentation.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfallrounder.app.PDFAllRounderApp
import com.pdfallrounder.app.data.document.OfficeHtmlRenderer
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
 * Renders the document to a formatted HTML page with [OfficeHtmlRenderer] (shown full screen
 * in a WebView, like Office displays it) and separately extracts its plain text for
 * read-aloud via [TTSEngine]. Both run on [Dispatchers.IO].
 */
class DocumentViewerViewModel(application: Application) : AndroidViewModel(application) {

    data class UiState(
        val text: String = "",
        val fileName: String = "",
        /** Absolute path of the rendered page (index.html), or null while loading / on failure. */
        val htmlPath: String? = null,
        val kind: OfficeHtmlRenderer.Kind? = null,
        val sheetNames: List<String> = emptyList(),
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
            val source = File(path)
            val rendered = withContext(Dispatchers.IO) {
                try {
                    val root = File(getApplication<Application>().cacheDir, "docview")
                    // Keep only the current document's render to bound cache size.
                    val key = "${source.absolutePath}|${source.lastModified()}|${source.length()}".hashCode()
                        .toUInt().toString(16)
                    root.listFiles()?.forEach { if (it.name != key) it.deleteRecursively() }
                    val outDir = File(root, key)
                    val cached = File(outDir, "index.html")
                    if (cached.exists() && cached.length() > 0) {
                        // Re-render is cheap but skipping it keeps re-opening instant.
                        OfficeHtmlRenderer.Result(cached, kindFor(source))
                    } else {
                        outDir.deleteRecursively()
                        OfficeHtmlRenderer.render(source, outDir)
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("DocumentViewerVM", "Render failed for ${source.name}: ${e.message}")
                    null
                }
            }
            val text = withContext(Dispatchers.IO) {
                try { OfficeTextExtractor.extractText(source) } catch (e: Throwable) { null }
            }
            if (rendered == null && text == null) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Unsupported or unreadable format.\nThe app reads PDF, DOCX, XLSX, PPTX and text files."
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    text = text.orEmpty(),
                    htmlPath = rendered?.htmlFile?.absolutePath,
                    kind = rendered?.kind,
                    sheetNames = rendered?.sheetNames ?: emptyList()
                )
            }
        }
    }

    private fun kindFor(file: File): OfficeHtmlRenderer.Kind = when (file.extension.lowercase()) {
        "docx" -> OfficeHtmlRenderer.Kind.PAGED
        "xlsx", "csv", "tsv" -> OfficeHtmlRenderer.Kind.SPREADSHEET
        "pptx" -> OfficeHtmlRenderer.Kind.SLIDES
        else -> OfficeHtmlRenderer.Kind.TEXT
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
