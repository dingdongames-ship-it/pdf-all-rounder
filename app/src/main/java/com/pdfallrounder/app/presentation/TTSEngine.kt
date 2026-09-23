package com.pdfallrounder.app.presentation

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Wraps Android's built-in [TextToSpeech] engine for reading PDF page text aloud.
 *
 * Supports play, stop, speed control, and a completion callback for auto-advancing
 * to the next page in the reader.
 */
class TTSEngine(context: Context) {

    private val tts: TextToSpeech = TextToSpeech(context, TextToSpeech.OnInitListener { status ->
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.US
            tts.setSpeechRate(currentSpeed)
            _isInitialized = true
        }
    })

    private var _isInitialized = false
    val isInitialized: Boolean get() = _isInitialized

    /** Whether the engine is currently speaking. */
    var isSpeaking: Boolean = false
        private set

    /** Current speech rate (0.5 = half speed, 2.0 = double speed). */
    var currentSpeed: Float = 1.0f
        private set

    /** Callback invoked when an utterance completes. */
    var onUtteranceCompleted: (() -> Unit)? = null

    /** Callback invoked when an utterance starts. */
    var onUtteranceStarted: (() -> Unit)? = null

    /** Callback invoked with character range [start, end] currently being spoken. */
    var onRangeStart: ((start: Int, end: Int) -> Unit)? = null

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeaking = true
                onUtteranceStarted?.invoke()
            }

            @Deprecated("Deprecated in Java")
            override fun onDone(utteranceId: String?) {
                isSpeaking = false
                onUtteranceCompleted?.invoke()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isSpeaking = false
            }

            @Deprecated("Deprecated in Java")
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                isSpeaking = false
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                onRangeStart?.invoke(start, end)
            }
        })
    }

    /**
     * Speak the given [text]. Any ongoing speech is flushed (stopped and replaced).
     * Returns immediately — use [onUtteranceCompleted] for post-speech actions.
     */
    fun speak(text: String, speed: Float = currentSpeed) {
        if (!_isInitialized || text.isBlank()) return
        setSpeed(speed)
        val params = android.os.Bundle()
        val utteranceId = "page_${System.currentTimeMillis()}"
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    /** Get the names of all available TTS voices on this device. */
    fun getAvailableVoiceNames(): List<String> {
        if (!_isInitialized) return emptyList()
        return tts.voices?.map { it.name }?.distinct() ?: emptyList()
    }

    /** Get the current voice name, or empty if unavailable. */
    fun getCurrentVoiceName(): String {
        if (!_isInitialized) return ""
        return tts.voice?.name ?: ""
    }

    /** Select a voice by name. */
    fun setVoiceByName(name: String) {
        if (!_isInitialized) return
        val voice = tts.voices?.firstOrNull { it.name == name } ?: return
        tts.voice = voice
    }

    /** Stop any ongoing speech immediately. */
    fun stop() {
        tts.stop()
        isSpeaking = false
    }

    /**
     * Set the speech rate.
     * @param rate 0.5f (half speed) to 2.0f (double speed). 1.0f is normal.
     */
    fun setSpeed(rate: Float) {
        currentSpeed = rate.coerceIn(0.5f, 2.0f)
        if (_isInitialized) {
            tts.setSpeechRate(currentSpeed)
        }
    }

    /** Release all TTS resources. Must be called when done. */
    fun shutdown() {
        tts.stop()
        tts.shutdown()
        isSpeaking = false
    }
}
