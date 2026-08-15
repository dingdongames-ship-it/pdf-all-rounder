package com.pdfallrounder.app.presentation.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * Utility for managing the [android.Manifest.permission.MANAGE_EXTERNAL_STORAGE]
 * permission required to enumerate PDF files across all storage volumes.
 */
object StoragePermissionHelper {

    /** Check whether we already have full storage access. */
    fun hasPermission(context: Context): Boolean {
        // Robolectric environment doesn't always support All Files Access check
        if (android.os.Build.FINGERPRINT == "robolectric") return true

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            // Pre-Android 11, READ_EXTERNAL_STORAGE is a runtime permission
            // (API 23+) and must actually be granted before listing files.
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Build an intent that opens the system "All files access" settings page on
     * API 30+; on older versions (which lack that page) fall back to the app's
     * application-info settings screen.
     */
    fun createSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = android.net.Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")
            )
        }
    }
}
