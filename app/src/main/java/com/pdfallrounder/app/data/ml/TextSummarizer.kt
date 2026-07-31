package com.pdfallrounder.app.data.ml

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/**
 * On-device extractive text summarizer.
 *
 * Uses keyword frequency analysis (TF-IDF-like scoring) to identify
 * the most important sentences in a document. No ML model required —
 * entirely statistical and runs instantly on any text.
 *
 * Target summary length: ~30% of original sentence count (3–8 sentences).
 */
class TextSummarizer(private val context: Context) {

    companion object {
        private const val TAG = "TextSummarizer"
        private const val MAX_SUMMARY_SENTENCES = 8
        private const val MIN_SUMMARY_SENTENCES = 3
        private const val SUMMARY_RATIO = 0.3f

        // Common English stop words to ignore during scoring
        private val STOP_WORDS = setOf(
            "the", "and", "for", "are", "but", "not", "you", "all", "can", "had",
            "her", "was", "one", "our", "out", "has", "have", "been", "some", "them",
            "than", "its", "over", "such", "that", "this", "with", "will", "each",
            "make", "like", "from", "they", "been", "said", "what", "when", "where",
            "which", "their", "there", "would", "about", "could", "other", "after",
            "into", "more", "these", "those", "until", "while", "because", "before",
            "between", "should", "without", "also", "any", "did", "does", "done",
            "being", "just", "very", "many", "then", "than", "too", "well",
            "even", "still", "already", "yet", "may", "though", "every", "both",
            "much", "here", "there", "down", "up", "off", "above", "below",
            "under", "again", "further", "once", "only", "same", "so",
            "why", "how", "own", "who", "whom", "now", "very", "really"
        )
    }

    /** Initialize (no-op for statistical summarizer — kept for API compatibility). */
    fun init(): Boolean = true

    /**
     * Summarize the given [text] using extractive summarization.
     *
     * Algorithm:
     * 1. Tokenize into sentences
     * 2. Build word frequency table (excluding stop words)
     * 3. Score each sentence as the sum of its word frequencies
     * 4. Select the top ~30% of sentences while preserving original order
     * 5. Join and return
     *
     * @return A concise summary, or the original text truncated if too short.
     */
    suspend fun summarize(text: String): String = withContext(Dispatchers.Default) {
        if (text.length < 200) {
            return@withContext text
        }

        try {
            val sentences = extractSentences(text)
            if (sentences.size < 4) {
                return@withContext sentences.joinToString(" ")
            }

            // Build word frequency (filtering stop words)
            val wordFreq = mutableMapOf<String, Int>()
            for (sentence in sentences) {
                val words = sentence.lowercase()
                    .replace(Regex("[^a-zA-Z0-9\\s]"), "")
                    .split(Regex("\\s+"))
                    .filter { it.length > 2 && it !in STOP_WORDS }
                for (word in words) {
                    wordFreq[word] = (wordFreq[word] ?: 0) + 1
                }
            }

            if (wordFreq.isEmpty()) {
                return@withContext sentences.take(MIN_SUMMARY_SENTENCES).joinToString(" ")
            }

            // Score each sentence (normalized by length to avoid bias)
            data class ScoredSentence(val index: Int, val text: String, val score: Double)

            val scored = sentences.mapIndexed { idx, sentence ->
                val words = sentence.lowercase()
                    .replace(Regex("[^a-zA-Z0-9\\s]"), "")
                    .split(Regex("\\s+"))
                    .filter { it.length > 2 && it !in STOP_WORDS }

                val rawScore = words.sumOf { wordFreq[it]?.toDouble() ?: 0.0 }
                val normalizedScore = if (words.isNotEmpty()) {
                    rawScore / sqrt(words.size.toDouble())
                } else 0.0

                ScoredSentence(idx, sentence, normalizedScore)
            }

            val targetCount = (sentences.size * SUMMARY_RATIO)
                .toInt()
                .coerceIn(MIN_SUMMARY_SENTENCES, MAX_SUMMARY_SENTENCES)

            val selectedIndices = scored
                .sortedByDescending { it.score }
                .take(targetCount)
                .map { it.index }
                .sorted()

            val summary = selectedIndices.map { sentences[it] }.joinToString(" ")
            Log.i(TAG, "Summarized ${text.length} chars → ${summary.length} chars (${sentences.size}→${selectedIndices.size} sentences)")
            summary
        } catch (e: Exception) {
            Log.e(TAG, "Summarization failed", e)
            text.take(500) + "..."
        }
    }

    /** Release resources (no-op for statistical summarizer). */
    fun close() {
        Log.i(TAG, "TextSummarizer closed")
    }

    private fun extractSentences(text: String): List<String> {
        val raw = text.split(Regex("(?<=[.!?])\\s+"))
        return raw.map { it.trim() }.filter { it.length > 10 }
    }
}
