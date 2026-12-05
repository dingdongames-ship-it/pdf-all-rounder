package com.pdfallrounder.app.devtools

/**
 * RFC 8259 JSON formatter built on our own tokenizer. String and number tokens are copied
 * verbatim (no numeric round-tripping, escapes untouched) and key order is preserved; only
 * the whitespace between tokens is re-emitted.
 */
object JsonFormatter {
    private const val MAX_DEPTH = 512

    fun format(input: String, indent: Int = 2): String = Parser(input, indent.coerceAtLeast(0)).run()

    fun minify(input: String): String = Parser(input, 0).run()

    fun validate(input: String) {
        Parser(input, 0).run()
    }

    private class Parser(private val s: String, private val indent: Int) {
        private var pos = 0
        private val out = StringBuilder(s.length)

        fun run(): String {
            skipWs()
            value(0, 0)
            skipWs()
            if (pos < s.length) fail("Unexpected character")
            return out.toString()
        }

        private fun fail(detail: String, at: Int = pos): Nothing {
            var line = 1
            var col = 1
            for (i in 0 until at.coerceAtMost(s.length)) {
                if (s[i] == '\n') {
                    line++
                    col = 1
                } else {
                    col++
                }
            }
            throw DevToolException(ErrorKind.INVALID_JSON, line, col, detail)
        }

        private fun skipWs() {
            while (pos < s.length) {
                val c = s[pos]
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++ else break
            }
        }

        private fun newline(level: Int) {
            if (indent == 0) return
            out.append('\n')
            repeat(level * indent) { out.append(' ') }
        }

        private fun value(level: Int, depth: Int) {
            if (pos >= s.length) fail("Unexpected end of input")
            when (s[pos]) {
                '{' -> container('{', '}', level, depth, isObject = true)
                '[' -> container('[', ']', level, depth, isObject = false)
                '"' -> string()
                't' -> literal("true")
                'f' -> literal("false")
                'n' -> literal("null")
                else -> number()
            }
        }

        private fun container(open: Char, close: Char, level: Int, depth: Int, isObject: Boolean) {
            if (depth + 1 > MAX_DEPTH) fail("Nesting too deep")
            out.append(open)
            pos++
            skipWs()
            if (pos < s.length && s[pos] == close) {
                pos++
                out.append(close)
                return
            }
            while (true) {
                newline(level + 1)
                if (isObject) {
                    if (pos >= s.length || s[pos] != '"') fail("Expected a string key")
                    string()
                    skipWs()
                    if (pos >= s.length || s[pos] != ':') fail("Expected ':'")
                    pos++
                    out.append(':')
                    if (indent > 0) out.append(' ')
                    skipWs()
                }
                value(level + 1, depth + 1)
                skipWs()
                if (pos >= s.length) fail("Unexpected end of input")
                when (s[pos]) {
                    ',' -> {
                        pos++
                        out.append(',')
                        skipWs()
                    }
                    close -> {
                        pos++
                        newline(level)
                        out.append(close)
                        return
                    }
                    else -> fail("Expected ',' or '$close'")
                }
            }
        }

        private fun literal(word: String) {
            if (!s.startsWith(word, pos)) fail("Unexpected character")
            out.append(word)
            pos += word.length
        }

        private fun string() {
            val start = pos
            pos++ // opening quote
            while (true) {
                if (pos >= s.length) fail("Unterminated string", start)
                val c = s[pos]
                when {
                    c == '"' -> {
                        pos++
                        out.append(s, start, pos)
                        return
                    }
                    c < ' ' -> fail("Control character in string")
                    c == '\\' -> {
                        pos++
                        if (pos >= s.length) fail("Unterminated string", start)
                        when (s[pos]) {
                            '"', '\\', '/', 'b', 'f', 'n', 'r', 't' -> pos++
                            'u' -> {
                                pos++
                                repeat(4) {
                                    if (pos >= s.length || !isHex(s[pos])) fail("Invalid \\u escape")
                                    pos++
                                }
                            }
                            else -> fail("Invalid escape")
                        }
                    }
                    else -> pos++
                }
            }
        }

        private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

        private fun digits(): Boolean {
            val begin = pos
            while (pos < s.length && s[pos] in '0'..'9') pos++
            return pos > begin
        }

        private fun number() {
            val start = pos
            if (pos < s.length && s[pos] == '-') pos++
            if (pos >= s.length) fail("Unexpected end of input")
            if (s[pos] == '0') {
                pos++
            } else if (s[pos] in '1'..'9') {
                digits()
            } else {
                fail("Unexpected character")
            }
            if (pos < s.length && s[pos] == '.') {
                pos++
                if (!digits()) fail("Digits expected after '.'")
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                if (!digits()) fail("Digits expected in exponent")
            }
            out.append(s, start, pos)
        }
    }
}
