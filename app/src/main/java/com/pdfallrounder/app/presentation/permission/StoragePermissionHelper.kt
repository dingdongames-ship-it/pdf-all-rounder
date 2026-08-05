package com.pdfallrounder.app.presentation.permission

import android.content.Context
import android.content.Intent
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
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            // Pre-Android 11 uses the normal READ/WRITE_EXTERNAL_STORAGE path;
            // those permissions are declared in the manifest and granted at install time
            // for API < 30 when targeting API 36? Actually, for API 29-, it's runtime.
            // We handle this in the Activity with the standard requestPermissions flow.
            true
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
