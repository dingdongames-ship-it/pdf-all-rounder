package com.pdfallrounder.app.presentation.security

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/**
 * Screen security utilities to prevent screenshots and screen recording
 * on sensitive screens.
 *
 * Uses [WindowManager.LayoutParams.FLAG_SECURE] to prevent:
 * - Screenshots (most devices)
 * - Screen recording (most devices)
 * - Task switcher previews (API 21+)
 * - Wear OS companion app mirroring
 *
 * Note: FLAG_SECURE cannot prevent all screen capture methods on rooted
 * devices or with accessibility services, but it is the strongest
 * protection available on non-rooted stock devices.
 */
object ScreenSecurity {

    /**
     * Enable screenshot prevention on the given activity.
     * Call in [Activity.onResume] for maximum protection.
     */
    fun preventScreenshot(activity: Activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    /**
     * Allow screenshots on the given activity.
     * Call in [Activity.onPause] or when leaving a sensitive screen.
     */
    fun allowScreenshot(activity: Activity) {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    /**
     * Check if screenshot prevention is currently active.
     */
    fun isScreenshotPrevented(activity: Activity): Boolean {
        return (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
    }
}
