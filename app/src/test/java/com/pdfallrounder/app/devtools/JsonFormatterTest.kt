package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JsonFormatterTest {
    @Test
    fun formatIndentsTwoSpaces() {
        val expected = "{\n  \"a\": [\n    1,\n    2\n  ],\n  \"b\": {}\n}"
        assertEquals(expected, JsonFormatter.format("{\"a\":[1,2],\"b\":{}}"))
    }

    @Test
    fun emptyArrayStaysOnOneLine() {
        assertEquals("[]", JsonFormatter.format("[ ]"))
    }

    @Test
    fun minifyRemovesWhitespace() {
        assertEquals("{\"a\":[1,2]}", JsonFormatter.minify("{ \"a\" : [ 1 , 2 ] }"))
    }

    @Test
    fun preservesNumberAndEscapeText() {
        val input = "{\"n\":12345678901234567890,\"f\":1.10,\"s\":\"\\u00e9\"}"
        assertEquals(input, JsonFormatter.minify(input))
    }

    @Test
    fun keepsKeyOrder() {
        assertEquals("{\"z\":1,\"a\":2}", JsonFormatter.minify("{\"z\":1,\"a\":2}"))
    }

    @Test
    fun errorReportsLineAndColumn() {
        val e = assertThrows(DevToolException::class.java) {
            JsonFormatter.validate("{\n  \"a\": 1,\n  \"b\": }")
        }
        assertEquals(ErrorKind.INVALID_JSON, e.kind)
        assertEquals(3, e.line)
        assertEquals(8, e.column)
    }

    @Test
    fun rejectsTrailingGarbage() {
        val e = assertThrows(DevToolException::class.java) { JsonFormatter.validate("{} x") }
        assertEquals(ErrorKind.INVALID_JSON, e.kind)
    }

    @Test
    fun acceptsTopLevelScalars() {
        JsonFormatter.validate("\"x\"")
        JsonFormatter.validate("true")
        JsonFormatter.validate("-0.5e3")
    }

    @Test
    fun rejectsTooDeepNesting() {
        val e = assertThrows(DevToolException::class.java) {
            JsonFormatter.validate("[".repeat(600) + "]".repeat(600))
        }
        assertEquals(ErrorKind.INVALID_JSON, e.kind)
    }

    @Test
    fun rejectsBadNumbersTrailingCommaAndRawNewlineInString() {
        assertThrows(DevToolException::class.java) { JsonFormatter.validate("01") }
        assertThrows(DevToolException::class.java) { JsonFormatter.validate("[1,]") }
        assertThrows(DevToolException::class.java) { JsonFormatter.validate("\"a\nb\"") }
    }
}
