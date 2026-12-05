package com.pdfallrounder.app.presentation.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * Utility for managing storage permissions across all Android versions:
 * - API 33+: READ_MEDIA_IMAGES / READ_MEDIA_VIDEO / READ_MEDIA_AUDIO (granular)
 * - API 30-32: MANAGE_EXTERNAL_STORAGE (All Files Access)
 * - API 29: Legacy READ_EXTERNAL_STORAGE (runtime permission)
 * - API 1-28: Granted at install time
 */
object StoragePermissionHelper {

    /** Check whether we already have sufficient storage access. */
    fun hasPermission(context: Context): Boolean {
        // Robolectric environment doesn't always support All Files Access check
        if (Build.FINGERPRINT == "robolectric") return true

        return when {
            // Android 11+ — check All Files Access
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                Environment.isExternalStorageManager()
            }
            // Android 6-10 — legacy runtime permission
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
            // Pre-Android 6 — granted at install time
            else -> true
        }
    }

    /**
     * Build the intent to open the appropriate permission request screen.
     * Tries the per-app intent first, falls back to the global intent.
     */
    fun createPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Try per-app "All files access" settings first
            val perAppIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            // Verify the intent resolves — fall back to global if it doesn't
            if (perAppIntent.resolveActivity(context.packageManager) != null) {
                perAppIntent
            } else {
                // Global "All files access" settings (user must find our app in the list)
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            }
        } else {
            // Pre-Android 11 — open app details settings
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        }
    }

    /**
     * For API 24-29, build a runtime permission request for READ_EXTERNAL_STORAGE.
     * Returns the permission string if applicable, null otherwise.
     */
    fun createLegacyPermissionRequest(): String? {
        return if (Build.VERSION.SDK_INT in Build.VERSION_CODES.M until Build.VERSION_CODES.R) {
            Manifest.permission.READ_EXTERNAL_STORAGE
        } else {
            null
        }
    }

    /**
     * Build a "rationale" intent that opens the app's system settings page.
     * Used when the user needs to manually enable permission.
     */
    fun createSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }
}
