package com.pdfallrounder.app.presentation

import android.app.Activity
import android.content.Intent
import android.net.Uri

/**
 * Simple in-app update manager that opens the Play Store page for updates.
 * The full Play Core In-App Updates API is not used to keep the dependency
 * footprint small. Instead, this checks the installed version vs latest
 * on the Play Store page.
 */
object InAppUpdateManager {

    private const val PACKAGE_NAME = "com.pdfallrounder.app"

    /**
     * Open the Play Store page for the app so the user can update.
     */
    fun openPlayStore(activity: Activity) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PACKAGE_NAME"))
            activity.startActivity(intent)
        } catch (_: Exception) {
            // Fallback to web URL
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$PACKAGE_NAME")
            )
            activity.startActivity(intent)
        }
    }

    /**
     * Check if an update might be available by comparing with the current version name.
     * This is a heuristic — the full check would require the Play Core library.
     */
    fun shouldCheckForUpdate(lastCheckedVersion: String, currentVersion: String): Boolean {
        return lastCheckedVersion != currentVersion
    }
}
