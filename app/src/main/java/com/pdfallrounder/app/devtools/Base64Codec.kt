package com.pdfallrounder.app.devtools

import android.util.Base64
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

object Base64Codec {
    const val MAX_FILE_BYTES = 5 * 1024 * 1024

    fun encode(bytes: ByteArray, urlSafe: Boolean): String {
        val flags = if (urlSafe) {
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        } else {
            Base64.NO_WRAP
        }
        return Base64.encodeToString(bytes, flags)
    }

    fun decode(text: String, urlSafe: Boolean): ByteArray {
        val compact = text.filterNot { it.isWhitespace() }.trimEnd('=')
        if (compact.length % 4 == 1) {
            throw DevToolException(ErrorKind.INVALID_BASE64, detail = "Invalid length")
        }
        val padded = compact + "=".repeat((4 - compact.length % 4) % 4)
        val flags = if (urlSafe) Base64.URL_SAFE else Base64.DEFAULT
        return try {
            Base64.decode(padded, flags)
        } catch (e: IllegalArgumentException) {
            throw DevToolException(ErrorKind.INVALID_BASE64, detail = e.message)
        }
    }

    fun decodeToTextOrNull(text: String, urlSafe: Boolean): String? {
        val bytes = decode(text, urlSafe)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            null
        }
    }
}
