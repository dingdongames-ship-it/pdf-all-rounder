package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class Base64CodecTest {
    @Test
    fun encodeStandard() {
        assertEquals("aGVsbG8/Pg==", Base64Codec.encode("hello?>".toByteArray(), false))
    }

    @Test
    fun encodeUrlSafeHasNoPadding() {
        assertEquals("aGVsbG8_Pg", Base64Codec.encode("hello?>".toByteArray(), true))
    }

    @Test
    fun decodeToleratesWhitespaceAndMissingPadding() {
        assertEquals("hello", Base64Codec.decodeToTextOrNull(" aGVs\nbG8 ", false))
    }

    @Test
    fun invalidThrows() {
        val e = assertThrows(DevToolException::class.java) { Base64Codec.decode("a*b", false) }
        assertEquals(ErrorKind.INVALID_BASE64, e.kind)
    }

    @Test
    fun binaryDecodeIsNotText() {
        val encoded = Base64Codec.encode(byteArrayOf(0xC3.toByte(), 0x28), false)
        assertNull(Base64Codec.decodeToTextOrNull(encoded, false))
    }
}
