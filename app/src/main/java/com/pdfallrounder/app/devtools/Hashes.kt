package com.pdfallrounder.app.devtools

import java.io.InputStream
import java.security.MessageDigest

enum class HashAlgorithm(val jcaName: String) {
    MD5("MD5"),
    SHA1("SHA-1"),
    SHA256("SHA-256"),
    SHA512("SHA-512"),
}

object Hashes {
    private const val CHUNK = 64 * 1024

    fun ofText(text: String): Map<HashAlgorithm, String> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return HashAlgorithm.values().associateWith { hex(MessageDigest.getInstance(it.jcaName).digest(bytes)) }
    }

    /** Reads [input] in 64 KB chunks, calling [ensureActive] once per chunk. Does not close the stream. */
    fun ofStream(input: InputStream, ensureActive: () -> Unit = {}): Map<HashAlgorithm, String> {
        val digests = HashAlgorithm.values().associateWith { MessageDigest.getInstance(it.jcaName) }
        val buffer = ByteArray(CHUNK)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (n == 0) continue
            ensureActive()
            digests.values.forEach { it.update(buffer, 0, n) }
        }
        return digests.mapValues { hex(it.value.digest()) }
    }

    private fun hex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(Character.forDigit(v ushr 4, 16)).append(Character.forDigit(v and 0xF, 16))
        }
        return sb.toString()
    }
}
