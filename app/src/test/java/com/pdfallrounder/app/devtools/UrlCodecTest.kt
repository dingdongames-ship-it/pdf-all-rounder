package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UrlCodecTest {
    @Test
    fun encodes() {
        assertEquals("a+b%26c%3D%C3%A9", UrlCodec.encode("a b&c=é"))
    }

    @Test
    fun decodesBack() {
        assertEquals("a b&c=é", UrlCodec.decode("a+b%26c%3D%C3%A9"))
    }

    @Test
    fun badEscapeThrows() {
        val e = assertThrows(DevToolException::class.java) { UrlCodec.decode("%zz") }
        assertEquals(ErrorKind.INVALID_URL_ENCODING, e.kind)
    }
}
