package com.pdfallrounder.app.devtools

import android.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class JwtDecoderTest {
    private fun b64(s: String) =
        Base64.encodeToString(s.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun token(payload: String, sig: String = "sig") =
        b64("""{"alg":"HS256","typ":"JWT"}""") + "." + b64(payload) + "." + b64(sig)

    private val full = """{"sub":"1","exp":2000000000,"iat":1000000000}"""

    @Test
    fun validToken() {
        val i = JwtDecoder.decode(token(full), 1_500_000_000_000L)
        assertEquals(JwtStatus.VALID, i.status)
        assertEquals(2000000000L, i.exp)
        assertEquals(1000000000L, i.iat)
        assertTrue(i.header.contains("\"alg\": \"HS256\""))
    }

    @Test
    fun expired() {
        assertEquals(JwtStatus.EXPIRED, JwtDecoder.decode(token(full), 2_100_000_000_000L).status)
    }

    @Test
    fun notYetValid() {
        val t = token("""{"exp":2000000000,"nbf":1900000000}""")
        assertEquals(JwtStatus.NOT_YET_VALID, JwtDecoder.decode(t, 1_500_000_000_000L).status)
    }

    @Test
    fun noExpiry() {
        assertEquals(JwtStatus.NO_EXPIRY, JwtDecoder.decode(token("""{"sub":"1"}"""), 0).status)
    }

    @Test
    fun malformedThrows() {
        for (bad in listOf("abc", "a.b")) {
            val e = assertThrows(DevToolException::class.java) { JwtDecoder.decode(bad, 0) }
            assertEquals(ErrorKind.INVALID_JWT, e.kind)
        }
    }

    @Test
    fun emptySignatureDecodes() {
        val t = b64("""{"alg":"none"}""") + "." + b64("""{"a":1}""") + "."
        assertEquals(JwtStatus.NO_EXPIRY, JwtDecoder.decode(t, 0).status)
    }
}
