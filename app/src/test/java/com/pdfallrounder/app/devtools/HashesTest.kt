package com.pdfallrounder.app.devtools

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.MessageDigest

class HashesTest {
    @Test
    fun knownVectorsForAbc() {
        val h = Hashes.ofText("abc")
        assertEquals("900150983cd24fb0d6963f7d28e17f72", h[HashAlgorithm.MD5])
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", h[HashAlgorithm.SHA1])
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", h[HashAlgorithm.SHA256])
        assertEquals(
            "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f",
            h[HashAlgorithm.SHA512],
        )
    }

    @Test
    fun streamMatchesDigest() {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        val result = Hashes.ofStream(ByteArrayInputStream(bytes))
        for (alg in HashAlgorithm.values()) {
            val expected = MessageDigest.getInstance(alg.jcaName).digest(bytes)
                .joinToString("") { "%02x".format(it) }
            assertEquals(expected, result[alg])
        }
    }

    @Test
    fun ensureActiveCalledOncePerChunk() {
        var calls = 0
        Hashes.ofStream(ByteArrayInputStream(ByteArray(200_000))) { calls++ }
        assertEquals(4, calls) // 200000 bytes in 64 KB chunks
    }

    @Test
    fun emptySha256() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Hashes.ofText("")[HashAlgorithm.SHA256],
        )
    }
}
