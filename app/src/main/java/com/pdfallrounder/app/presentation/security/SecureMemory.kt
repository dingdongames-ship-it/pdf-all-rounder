package com.pdfallrounder.app.presentation.security

import java.security.SecureRandom

/**
 * Secure memory utilities to minimize the window during which
 * sensitive data (passwords, encryption keys, tokens) exists in memory.
 *
 * Key principles:
 * - Overwrite arrays before releasing them (zeroize)
 * - Use `char[]` instead of `String` for passwords (Strings are immutable
 *   and interned — they can't be zeroed and may persist in the heap)
 * - Minimize the lifetime of sensitive data in memory
 */
object SecureMemory {

    /**
     * Overwrite a byte array with zeros to prevent lingering sensitive data.
     * Call this after using passwords, encryption keys, or tokens.
     */
    fun clearBytes(data: ByteArray?) {
        if (data == null) return
        data.fill(0)
    }

    /**
     * Overwrite a char array with zeros.
     * Always prefer char[] over String for passwords.
     */
    fun clearChars(data: CharArray?) {
        if (data == null) return
        data.fill('\u0000')
    }

    /**
     * Clear a StringBuilder that held sensitive text.
     * After calling this, the content is replaced with zeros.
     */
    fun clearStringBuilder(sb: StringBuilder?) {
        if (sb == null) return
        for (i in sb.indices) {
            sb.setCharAt(i, '\u0000')
        }
        sb.clear()
    }

    /**
     * Generate a cryptographically secure random byte array.
     * Use for nonces, IVs, and other random security material.
     */
    fun secureRandomBytes(size: Int): ByteArray {
        val bytes = ByteArray(size)
        SecureRandom().nextBytes(bytes)
        return bytes
    }

    /**
     * Constant-time comparison of two byte arrays to prevent timing attacks.
     * Returns true if both arrays are equal.
     */
    fun constantTimeEquals(a: ByteArray?, b: ByteArray?): Boolean {
        if (a == null || b == null) return false
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].toInt() xor b[i].toInt())
        }
        return diff == 0
    }

    /**
     * Constant-time comparison of two strings to prevent timing attacks
     * on password verification.
     */
    fun constantTimeEquals(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return constantTimeEquals(a.toByteArray(), b.toByteArray())
    }

    /**
     * Create a password char array from a String, then clear the original String
     * reference. Returns the char array which must be cleared with [clearChars]
     * after use.
     */
    fun toSecureChars(password: String): CharArray {
        val chars = password.toCharArray()
        // We can't clear the original String (it's immutable), but we
        // return the char array which CAN be zeroed after use.
        return chars
    }
}
