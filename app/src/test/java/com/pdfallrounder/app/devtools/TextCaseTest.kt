package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCaseTest {
    @Test
    fun styles() {
        val s = "hello world foo"
        assertEquals("helloWorldFoo", TextCase.convert(s, CaseStyle.CAMEL))
        assertEquals("hello_world_foo", TextCase.convert(s, CaseStyle.SNAKE))
        assertEquals("hello-world-foo", TextCase.convert(s, CaseStyle.KEBAB))
        assertEquals("Hello World Foo", TextCase.convert(s, CaseStyle.TITLE))
        assertEquals("HELLO WORLD FOO", TextCase.convert(s, CaseStyle.UPPER))
        assertEquals("hello world foo", TextCase.convert("Hello WORLD Foo", CaseStyle.LOWER))
    }

    @Test
    fun boundaries() {
        assertEquals("http_server_error", TextCase.convert("HTTPServerError", CaseStyle.SNAKE))
        assertEquals("myVarName", TextCase.convert("my-var_name", CaseStyle.CAMEL))
    }

    @Test
    fun counts() {
        assertEquals(TextCounts(5, 3, 3, 2), TextCase.counts("a b\nc"))
        assertEquals(TextCounts(0, 0, 0, 0), TextCase.counts(""))
    }
}
