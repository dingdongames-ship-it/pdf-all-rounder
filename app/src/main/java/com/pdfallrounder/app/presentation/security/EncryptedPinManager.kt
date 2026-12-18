package com.pdfallrounder.app.presentation.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Manages PIN storage and verification using Android Keystore-backed encryption.
 *
 * The PIN is never stored in plaintext. It is salted with a per-device random salt
 * and hashed with PBKDF2-HMAC-SHA256 (600,000 iterations) before persistence.
 * The encrypted preferences file itself is backed by AES-256-GCM via the Android
 * Keystore, so even rooted devices cannot trivially extract the hash.
 */
object EncryptedPinManager {

    private const val PREFS_NAME = "pin_secure_prefs"
    private const val KEY_HASHED_PIN = "hashed_pin"
    private const val KEY_SALT = "pin_salt"
    private const val KEY_PIN_SET = "pin_set"
    private const val PBKDF2_ITERATIONS = 600_000
    private const val SALT_LENGTH = 32

    private fun getMasterKey(context: Context): MasterKey {
        val spec = KeyGenParameterSpec.Builder(
            MasterKey.DEFAULT_MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        return MasterKey.Builder(context)
            .setKeyGenParameterSpec(spec)
            .build()
    }

    private fun getPrefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREFS_NAME,
        getMasterKey(context),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    /** Check if a PIN has been set up. */
    fun isPinSet(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_PIN_SET, false)
    }

    /** Set or change the PIN. The old PIN is required if one already exists. */
    fun setPin(context: Context, newPin: String, oldPin: String? = null): Boolean {
        val prefs = getPrefs(context)

        // If a PIN already exists, verify the old one first
        if (isPinSet(context)) {
            if (oldPin == null || !verifyPin(context, oldPin)) {
                return false
            }
        }

        val salt = generateSalt()
        val hash = hashPin(newPin, salt)

        prefs.edit().apply {
            putString(KEY_SALT, salt)
            putString(KEY_HASHED_PIN, hash)
            putBoolean(KEY_PIN_SET, true)
            apply()
        }
        return true
    }

    /** Verify a PIN attempt against the stored hash. */
    fun verifyPin(context: Context, pin: String): Boolean {
        val prefs = getPrefs(context)
        val storedHash = prefs.getString(KEY_HASHED_PIN, null) ?: return false
        val storedSalt = prefs.getString(KEY_SALT, null) ?: return false

        val inputHash = hashPin(pin, storedSalt)
        return constantTimeEquals(storedHash, inputHash)
    }

    /** Remove the stored PIN entirely. Requires current PIN to succeed. */
    fun removePin(context: Context, currentPin: String): Boolean {
        if (!verifyPin(context, currentPin)) return false

        getPrefs(context).edit().apply {
            remove(KEY_HASHED_PIN)
            remove(KEY_SALT)
            putBoolean(KEY_PIN_SET, false)
            apply()
        }
        return true
    }

    /** Generate a random salt for PBKDF2. */
    private fun generateSalt(): String {
        val salt = ByteArray(SALT_LENGTH)
        SecureRandom().nextBytes(salt)
        return salt.joinToString("") { "%02x".format(it) }
    }

    /**
     * Hash a PIN with PBKDF2-HMAC-SHA256.
     * Returns a hex-encoded string of the derived key.
     */
    private fun hashPin(pin: String, saltHex: String): String {
        val salt = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = factory.generateSecret(spec).encoded
        return hash.joinToString("") { "%02x".format(it) }
    }

    /**
     * Constant-time string comparison to prevent timing attacks on PIN verification.
     * Uses a simple byte-by-byte XOR approach.
     */
    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
