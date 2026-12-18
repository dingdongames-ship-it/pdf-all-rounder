package com.pdfallrounder.app.devtools

import java.net.URLDecoder
import java.net.URLEncoder

object UrlCodec {
    fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")

    fun decode(text: String): String = try {
        URLDecoder.decode(text, "UTF-8")
    } catch (e: IllegalArgumentException) {
        throw DevToolException(ErrorKind.INVALID_URL_ENCODING, detail = e.message)
    }
}
