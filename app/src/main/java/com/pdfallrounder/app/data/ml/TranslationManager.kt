package com.pdfallrounder.app.data.ml

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Target languages offered in the translate UI (code to display label). */
object TranslateLanguages {
    val options: List<Pair<String, String>> = listOf(
        "hi" to "Hindi",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "ar" to "Arabic",
        "zh" to "Chinese",
        "ja" to "Japanese",
        "pt" to "Portuguese",
        "ru" to "Russian",
        "ko" to "Korean",
        "en" to "English"
    )
}

/**
 * On-device document translation via ML Kit.
 *
 * Models download lazily on first use per language pair and are cached on
 * device thereafter — fully offline once downloaded. Callers pass a context
 * purely to drive the model-download conditions (Wi-Fi preference).
 */
class TranslationManager(private val context: Context) {

    /** Translate [text] (Latin source) into the language for [targetTag]. */
    suspend fun translate(text: String, targetTag: String): String =
        withContext(Dispatchers.IO) {
            if (text.isBlank()) return@withContext ""

            // NOTE: in this ML Kit version the TranslateLanguage.* constants are
            // ISO-639 language-tag Strings, and the Builder takes tags directly.
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(targetTag)
                .build()
            val translator = Translation.getClient(options)
            try {
                translator.downloadModelIfNeeded().await()
                // ML Kit truncates very long single-call inputs, so chunk the
                // document by paragraph and translate each piece sequentially.
                val translated = StringBuilder()
                for (chunk in chunkText(text)) {
                    if (translated.isNotEmpty()) translated.append('\n')
                    translated.append(translator.translate(chunk).await())
                }
                translated.toString()
            } finally {
                translator.close()
            }
        }

    /** Split [text] into paragraph-aligned pieces safe for a single translate call.
     *  Paragraphs longer than [maxChars] are hard-split so no single call exceeds the limit. */
    private fun chunkText(text: String, maxChars: Int = 4000): List<String> {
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
                // A single unbroken paragraph over the limit is split directly.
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

    /** Adapts an ML Kit [Task] to suspend — listeners fire on the main thread by default. */
    private suspend fun <T> Task<T>.await(): T =
        suspendCancellableCoroutine { cont ->
            // Play Services Task results are platform-typed (nullable) — the cast
            // matches the generic signature that resume() requires.
            addOnSuccessListener { result -> cont.resume(result as T) }
            addOnFailureListener { cont.resumeWithException(it) }
            addOnCanceledListener { cont.cancel() }
        }
}
