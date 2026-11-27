package com.pdfallrounder.app.presentation.ui.ad

import android.app.Activity
import android.content.Context

/**
 * Post-action transition helper (AdMob interstitial SDK removed for an ad-free build).
 */
object InterstitialAdManager {
    const val COOLDOWN_MILLIS = 60_000L
    const val MIN_ACTIONS_THRESHOLD = 2

    var timeProvider: () -> Long = { System.currentTimeMillis() }

    fun initialize(context: Context) {
        // Ad SDK removed
    }

    fun loadAd(context: Context) {
        // Ad SDK removed
    }

    fun canShowAd(isPremium: Boolean): Boolean = false

    fun resetForTests() {
        timeProvider = { System.currentTimeMillis() }
    }

    fun showPostActionAd(
        activity: Activity,
        isPremium: Boolean,
        actionName: String = "action_complete",
        onDismissOrComplete: () -> Unit
    ) {
        onDismissOrComplete()
    }
}
