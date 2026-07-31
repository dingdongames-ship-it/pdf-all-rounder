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

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isSpeaking = true
            }

            override fun onDone(utteranceId: String?) {
                isSpeaking = false
                onUtteranceCompleted?.invoke()
            }

            override fun onError(utteranceId: String?) {
                isSpeaking = false
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                isSpeaking = false
            }
        })
    }

    /**
     * Speak the given [text]. Any ongoing speech is flushed (stopped and replaced).
     * Returns immediately — use [onUtteranceCompleted] for post-speech actions.
     */
    fun speak(text: String) {
        if (!_isInitialized || text.isBlank()) return

        val params = android.os.Bundle()
        // Use a unique utterance ID to track completion
        val utteranceId = "page_${System.currentTimeMillis()}"
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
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
