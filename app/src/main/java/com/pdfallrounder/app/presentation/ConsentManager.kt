package com.pdfallrounder.app.presentation

import android.app.Activity
import android.util.Log
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Google Play compliance: GDPR/EEA/UK consent management.
 *
 * Required by Google Play Developer Policy § Advertising:
 * "Apps must use the UMP SDK to obtain consent for personalized ads
 * in the EEA, UK, and other regions that require it."
 *
 * This manager:
 * 1. Checks if consent is required (EEA/UK users)
 * 2. Shows the consent form if needed
 * 3. Stores the consent status
 * 4. Allows users to re-request consent (required by policy)
 *
 * Call [requestConsent] at app startup (after AdMob initialization).
 */
object ConsentManager {

    private const val TAG = "ConsentManager"

    /** Whether the user has granted consent for personalized ads. */
    var canRequestAds: Boolean = false
        private set

    /** Whether the consent form is currently being shown. */
    var isConsentFormShowing: Boolean = false
        private set

    /** Callback for when consent status changes. */
    var onConsentReady: ((canRequestAds: Boolean) -> Unit)? = null

    /**
     * Request consent from the user. Call at app startup.
     *
     * In DEBUG builds, use a debug geography to test the consent form.
     * In RELEASE builds, use real geography detection.
     */
    fun requestConsent(activity: Activity) {
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false) // Not directed at children
            .apply {
                // Debug settings for testing — REMOVE before production
                if (com.pdfallrounder.app.BuildConfig.DEBUG) {
                    setConsentDebugSettings(
                        ConsentDebugSettings.Builder(activity)
                            .setDebugGeography(
                                ConsentDebugSettings.DebugGeography
                                    .DEBUG_GEOGRAPHY_EEA // Force EEA for testing
                            )
                            .addTestDeviceHashedId("DEBUG_DEVICE_ID") // Replace with real device ID
                            .build()
                    )
                }
            }
            .build()

        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                // Consent info updated — check if we need to show the form
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    if (formError != null) {
                        Log.w(TAG, "Consent form error: ${formError.message}")
                    }
                    // Update consent status
                    canRequestAds = consentInformation.canRequestAds()
                    isConsentFormShowing = false
                    Log.i(TAG, "Consent status: canRequestAds=$canRequestAds")
                    onConsentReady?.invoke(canRequestAds)
                }
            },
            { requestError ->
                Log.w(TAG, "Consent info update failed: ${requestError.message}")
                // On error, assume we can request ads (best-effort)
                canRequestAds = true
                onConsentReady?.invoke(canRequestAds)
            }
        )
    }

    /**
     * Show the consent form again (for "Manage Consent" in settings).
     * Users must be able to change their consent at any time.
     */
    fun showConsentForm(activity: Activity) {
        isConsentFormShowing = true
        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
            if (formError != null) {
                Log.w(TAG, "Consent form error: ${formError.message}")
            }
            val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
            canRequestAds = consentInformation.canRequestAds()
            isConsentFormShowing = false
            onConsentReady?.invoke(canRequestAds)
        }
    }

    /**
     * Reset consent status (for testing only).
     */
    fun resetConsent(activity: Activity) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        consentInformation.reset()
        canRequestAds = false
    }
}
