package com.pdfallrounder.app.presentation

import android.app.Activity

/**
 * Consent manager stub (ad & UMP tracking SDKs removed).
 */
object ConsentManager {
    var canRequestAds: Boolean = false
        private set

    var isConsentFormShowing: Boolean = false
        private set

    var onConsentReady: ((canRequestAds: Boolean) -> Unit)? = null

    fun requestConsent(activity: Activity) {
        canRequestAds = false
        isConsentFormShowing = false
        onConsentReady?.invoke(false)
    }

    fun showConsentForm(activity: Activity) {
        isConsentFormShowing = false
    }

    fun isPrivacyOptionsRequired(): Boolean = false
}
