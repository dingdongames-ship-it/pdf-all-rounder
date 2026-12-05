package com.pdfallrounder.app.presentation.ui.ad

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.pdfallrounder.app.presentation.ConsentManager

/**
 * Full-screen interstitial shown only at natural pauses, after a task the user finished
 * (file converted, merged, compressed, scanned), never while reading or editing.
 *
 * Pacing: at most one ad per [COOLDOWN_MILLIS], and only every [MIN_ACTIONS_THRESHOLD]
 * finished tasks. Premium users never see one. If no ad is ready, the app continues at once.
 * Nothing loads until [ConsentManager] allows ads and an interstitial unit is configured.
 */
object InterstitialAdManager {

    private const val TAG = "InterstitialAdManager"

    /** Minimum interval between full-screen ads. */
    const val COOLDOWN_MILLIS = 60_000L

    /** Finished tasks needed before an ad may show. */
    const val MIN_ACTIONS_THRESHOLD = 2

    private var interstitialAd: InterstitialAd? = null
    private var isLoading = false
    private var lastAdShowTime = 0L
    private var completedActionsCount = 0

    /** Injectable clock for unit tests. */
    var timeProvider: () -> Long = { System.currentTimeMillis() }

    /** Preload the first ad if consent already allows it. Safe to call before consent. */
    fun initialize(context: Context) {
        loadAd(context.applicationContext)
    }

    /** Load an ad in the background if allowed and none is cached or loading. */
    fun loadAd(context: Context) {
        val unitId = AdIds.INTERSTITIAL_AD_UNIT ?: return
        if (!ConsentManager.canRequestAds || interstitialAd != null || isLoading) return

        isLoading = true
        InterstitialAd.load(
            context.applicationContext,
            unitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isLoading = false
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    interstitialAd = null
                    isLoading = false
                    log("Interstitial failed to load: ${loadAdError.message} (${loadAdError.code})")
                }
            }
        )
    }

    /** Whether pacing rules would allow an ad right now. */
    fun canShowAd(isPremium: Boolean): Boolean {
        if (isPremium) return false
        val cooldownPassed = (timeProvider() - lastAdShowTime) >= COOLDOWN_MILLIS
        val thresholdReached = completedActionsCount >= MIN_ACTIONS_THRESHOLD
        return cooldownPassed && thresholdReached && interstitialAd != null
    }

    fun resetForTests() {
        interstitialAd = null
        isLoading = false
        lastAdShowTime = 0L
        completedActionsCount = 0
        timeProvider = { System.currentTimeMillis() }
    }

    /**
     * Call when a user-initiated task finishes. Shows an ad if pacing allows, then runs
     * [onDismissOrComplete]; otherwise runs it immediately.
     */
    fun showPostActionAd(
        activity: Activity,
        isPremium: Boolean,
        actionName: String = "action_complete",
        onDismissOrComplete: () -> Unit
    ) {
        if (isPremium) {
            onDismissOrComplete()
            return
        }
        completedActionsCount++

        if (activity.isFinishing || activity.isDestroyed) {
            onDismissOrComplete()
            return
        }

        val ad = interstitialAd
        if (ad == null || !canShowAd(isPremium = false)) {
            if (ad == null) loadAd(activity)
            onDismissOrComplete()
            return
        }

        // Count the ad as shown the moment it is used, so a second task finishing during the
        // ad can never trigger another one.
        interstitialAd = null
        lastAdShowTime = timeProvider()
        completedActionsCount = 0
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadAd(activity)
                onDismissOrComplete()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                log("Interstitial failed to show after '$actionName': ${adError.message}")
                loadAd(activity)
                onDismissOrComplete()
            }
        }
        ad.show(activity)
    }

    private fun log(message: String) {
        runCatching { Log.w(TAG, message) }
    }
}
