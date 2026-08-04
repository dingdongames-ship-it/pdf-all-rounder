package com.pdfallrounder.app.data.ml

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class TextSummarizerTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var summarizer: TextSummarizer

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // TextSummarizer takes a Context (kept for API compatibility); it is
        // a pure statistical summarizer and never reads from the context.
        summarizer = TextSummarizer(mockk(relaxed = true))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init returns true`() {
        assertTrue(summarizer.init())
    }

    @Test
    fun `summarize returns empty for empty input`() = runTest(testDispatcher) {
        val result = summarizer.summarize("")
        assertEquals("", result)
    }

    @Test
    fun `summarize returns text unchanged for single sentence`() = runTest(testDispatcher) {
        val text = "This is a single sentence with no period."
        val result = summarizer.summarize(text)
        assertEquals(text, result)
    }

    @Test
    fun `summarize returns text unchanged for short text`() = runTest(testDispatcher) {
        val text = "Short text without enough sentences for meaningful summarization beyond the limit check and full analysis."
        val result = summarizer.summarize(text)
        assertEquals(text.trim(), result.trim())
    }

    @Test
    fun `summarize returns first sentences for very short input`() = runTest(testDispatcher) {
        val text = "Sentence one. Sentence two. Sentence three."
        val result = summarizer.summarize(text)
        assertFalse(result.isBlank())
    }

    @Test
    fun `summarize returns representative content for longer text`() = runTest(testDispatcher) {
        val text = buildString {
            append("The quick brown fox jumps over the lazy dog. ")
            append("This is a completely different topic about weather patterns. ")
            append("The brown fox is known for its speed and agility. ")
            append("Scientists have studied fox behavior for decades. ")
            append("The lazy dog, on the other hand, prefers to sleep all day. ")
            append("Weather patterns are changing due to global climate shifts. ")
            append("Foxes can be found on every continent except Antarctica. ")
            append("Dogs have been domesticated for thousands of years. ")
            append("The relationship between foxes and dogs is complex. ")
            append("Both species belong to the Canidae family. ")
        }
        val result = summarizer.summarize(text)
        assertNotNull(result)
        assertTrue(result.length < text.length)
        // Should contain key topics
        assertTrue(result.contains("fox", ignoreCase = true))
    }

    @Test
    fun `summarize handles text with punctuation`() = runTest(testDispatcher) {
        val text = "Hello! How are you? I am fine. That is great. Goodbye!"
        val result = summarizer.summarize(text)
        assertFalse(result.isBlank())
    }

    @Test
    fun `summarize handles text with newlines`() = runTest(testDispatcher) {
        val text = "Line one.\nLine two.\nLine three.\nLine four.\nLine five."
        val result = summarizer.summarize(text)
        assertFalse(result.isBlank())
    }

    @Test
    fun `summarize returns deterministic results for same input`() = runTest(testDispatcher) {
        val text = "The first topic is important. The second topic is also relevant. " +
                "We should focus on the key findings. The results show clear patterns. " +
                "Further research is needed to confirm these conclusions."
        val result1 = summarizer.summarize(text)
        val result2 = summarizer.summarize(text)
        assertEquals(result1, result2)
    }

    @Test
    fun `summarize handles very long text`() = runTest(testDispatcher) {
        val sentences = (1..50).map { i ->
            "This is sentence number $i which contains some interesting information about topic $i."
        }
        val text = sentences.joinToString(". ") + "."
        val result = summarizer.summarize(text)
        assertFalse(result.isBlank())
        // Summary should be shorter than original
        assertTrue(result.length < text.length)
    }

    @Test
    fun `close is safe to call multiple times`() {
        summarizer.close()
        summarizer.close()
        assertTrue(true) // no exception
    }

    @Test
    fun `summarize handles mixed case stop words`() = runTest(testDispatcher) {
        val text = "The quick brown fox jumps over the lazy dog. " +
                "The fox is quick and brown. " +
                "The dog is lazy and slow. " +
                "Foxes are quick animals. " +
                "Dogs are loyal pets. " +
                "The quick fox prefers to hunt at dawn. " +
                "The lazy dog sleeps throughout the day. " +
                "Both foxes and dogs belong to the canine family. " +
                "Researchers continue to study the behavior of both animals."
        val result = summarizer.summarize(text)
        assertFalse(result.isBlank())
        assertTrue(result.length < text.length)
    }
}
