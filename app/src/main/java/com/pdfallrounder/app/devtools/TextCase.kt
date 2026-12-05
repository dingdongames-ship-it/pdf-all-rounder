package com.pdfallrounder.app.devtools

import java.util.Locale

enum class CaseStyle { UPPER, LOWER, TITLE, CAMEL, SNAKE, KEBAB }

data class TextCounts(val chars: Int, val charsNoSpaces: Int, val words: Int, val lines: Int)

object TextCase {
    private val separators = Regex("[\\s_\\-]+")
    private val boundary = Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")
    private val token = Regex("\\S+")

    fun convert(text: String, style: CaseStyle): String = when (style) {
        CaseStyle.UPPER -> text.uppercase(Locale.ROOT)
        CaseStyle.LOWER -> text.lowercase(Locale.ROOT)
        CaseStyle.TITLE -> token.replace(text) { capitalize(it.value) }
        CaseStyle.CAMEL -> words(text).mapIndexed { i, w ->
            if (i == 0) w.lowercase(Locale.ROOT) else capitalize(w)
        }.joinToString("")
        CaseStyle.SNAKE -> words(text).joinToString("_") { it.lowercase(Locale.ROOT) }
        CaseStyle.KEBAB -> words(text).joinToString("-") { it.lowercase(Locale.ROOT) }
    }

    fun counts(text: String): TextCounts = TextCounts(
        chars = text.length,
        charsNoSpaces = text.count { !it.isWhitespace() },
        words = text.split(Regex("\\s+")).count { it.isNotEmpty() },
        lines = if (text.isEmpty()) 0 else text.lines().size,
    )

    private fun capitalize(word: String): String =
        word.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }

    private fun words(text: String): List<String> =
        text.split(separators).flatMap { it.split(boundary) }.filter { it.isNotEmpty() }
}
