package com.pdfallrounder.app.data.repository

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import java.io.File
import java.io.FileOutputStream

/**
 * Handles sensitive data persistence using Android Jetpack Security (Crypto).
 */
class SecurityRepository(private val context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    /** Write data to an encrypted file in the app's internal storage. */
    fun writeEncryptedFile(fileName: String, data: ByteArray) {
        val file = File(context.filesDir, fileName)
        if (file.exists()) file.delete()

        val encryptedFile = EncryptedFile.Builder(
            context,
            file,
            masterKey,
            EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
        ).build()

        encryptedFile.openFileOutput().use { it.write(data) }
    }

    /** Read data from an encrypted file. */
    fun readEncryptedFile(fileName: String): ByteArray? {
        val file = File(context.filesDir, fileName)
        if (!file.exists()) return null

        return try {
            val encryptedFile = EncryptedFile.Builder(
                context,
                file,
                masterKey,
                EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB
            ).build()

            encryptedFile.openFileInput().use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
    }
}
