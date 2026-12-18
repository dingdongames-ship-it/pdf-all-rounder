package com.pdfallrounder.app.devtools

import org.json.JSONException
import org.json.JSONObject

enum class JwtStatus { VALID, EXPIRED, NOT_YET_VALID, NO_EXPIRY }

/** [header] and [payload] are pretty-printed JSON; [exp], [iat] and [nbf] are epoch seconds. */
data class JwtInfo(
    val header: String,
    val payload: String,
    val exp: Long?,
    val iat: Long?,
    val nbf: Long?,
    val status: JwtStatus,
)

object JwtDecoder {
    fun decode(token: String, nowMillis: Long): JwtInfo {
        val parts = token.trim().split('.')
        if (parts.size != 3) {
            throw DevToolException(ErrorKind.INVALID_JWT, detail = "Expected three dot-separated parts")
        }
        val header = decodePart(parts[0])
        val payload = decodePart(parts[1])
        val claims = try {
            JSONObject(payload)
        } catch (e: JSONException) {
            throw DevToolException(ErrorKind.INVALID_JWT, detail = e.message)
        }
        val exp = claim(claims, "exp")
        val iat = claim(claims, "iat")
        val nbf = claim(claims, "nbf")
        val nowSec = Math.floorDiv(nowMillis, 1000L)
        val status = when {
            exp != null && nowSec >= exp -> JwtStatus.EXPIRED
            nbf != null && nowSec < nbf -> JwtStatus.NOT_YET_VALID
            exp == null -> JwtStatus.NO_EXPIRY
            else -> JwtStatus.VALID
        }
        return JwtInfo(JsonFormatter.format(header), JsonFormatter.format(payload), exp, iat, nbf, status)
    }

    private fun decodePart(part: String): String {
        val text = try {
            Base64Codec.decodeToTextOrNull(part, urlSafe = true)
        } catch (e: DevToolException) {
            throw DevToolException(ErrorKind.INVALID_JWT, detail = e.detail)
        } ?: throw DevToolException(ErrorKind.INVALID_JWT, detail = "Part is not UTF-8 text")
        try {
            JsonFormatter.validate(text)
        } catch (e: DevToolException) {
            throw DevToolException(ErrorKind.INVALID_JWT, e.line, e.column, e.detail)
        }
        return text
    }

    private fun claim(o: JSONObject, name: String): Long? =
        (o.opt(name) as? Number)?.toLong()
}
