package com.pdfallrounder.app.presentation.ui.ad

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAdLoadCallback

/**
 * Intent-Driven Full-Screen / Rewarded Interstitial Ad Pacing Manager for PDF All Rounder.
 *
 * GOOGLE PLAY DISRUPTIVE ADS POLICY COMPLIANCE:
 * 1. Post-Action Only: Ads NEVER display during active tasks (e.g. while reading a PDF,
 *    drawing annotations, or typing text).
 * 2. Natural Pause Points: Ads trigger ONLY after an explicit user-initiated
 *    action completes (e.g., document saved, document exported, file converted, scan finished).
 * 3. Cooldown Pacing: Minimum 60-second cooldown between full-screen ads to prevent ad fatigue.
 * 4. Action-Capping: Requires at least 2 completed actions between consecutive ad impressions.
 * 5. Fail-Safe / Non-Blocking: If an ad is not ready, has failed to load, or the cooldown
 *    has not elapsed, the completion callback executes immediately without stalling the user.
 */
object InterstitialAdManager {

    private const val TAG = "InterstitialAdManager"

    /** Minimum interval between full-screen ad displays (60 seconds). */
    const val COOLDOWN_MILLIS = 60_000L

    /** Minimum number of completed natural-pause actions before an ad can trigger. */
    const val MIN_ACTIONS_THRESHOLD = 2

    private var rewardedAd: RewardedInterstitialAd? = null
    private var isLoading = false
    private var lastAdShowTime = 0L
    private var completedActionsCount = 0

    /**
     * Initializes the manager and pre-loads the first ad in the background.
     */
    fun initialize(context: Context) {
        loadAd(context.applicationContext)
    }

    /**
     * Pre-loads a rewarded interstitial ad asynchronously if one is not already cached.
     */
    fun loadAd(context: Context) {
        if (rewardedAd != null || isLoading) {
            return
        }

        isLoading = true
        runCatching {
            val adRequest = AdRequest.Builder().build()
            RewardedInterstitialAd.load(
                context,
                AdIds.REWARDED_INTERSTITIAL_AD_UNIT,
                adRequest,
                object : RewardedInterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedInterstitialAd) {
                        rewardedAd = ad
                        isLoading = false
                        runCatching { Log.d(TAG, "AdMob Rewarded Interstitial loaded successfully.") }
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        rewardedAd = null
                        isLoading = false
                        runCatching { Log.w(TAG, "AdMob Rewarded Interstitial failed to load: ${loadAdError.message} (code: ${loadAdError.code})") }
                    }
                }
            )
        }.onFailure {
            isLoading = false
        }
    }

    /** Injectable time provider for unit testing. Defaults to System.currentTimeMillis(). */
    var timeProvider: () -> Long = { System.currentTimeMillis() }

    /**
     * Checks whether an ad is allowed to show based on cooldown and pacing rules.
     */
    fun canShowAd(isPremium: Boolean): Boolean {
        if (isPremium) return false
        val now = timeProvider()
        val cooldownPassed = (now - lastAdShowTime) >= COOLDOWN_MILLIS
        val thresholdReached = completedActionsCount >= MIN_ACTIONS_THRESHOLD
        return cooldownPassed && thresholdReached && rewardedAd != null
    }

    /**
     * Resets pacing state (useful for unit tests and session resets).
     */
    fun resetForTests() {
        rewardedAd = null
        isLoading = false
        lastAdShowTime = 0L
        completedActionsCount = 0
        timeProvider = { System.currentTimeMillis() }
    }

    /**
     * Triggers a compliant "Post-Action" ad at natural transition points.
     *
     * @param activity The current host activity (must not be finishing or destroyed).
     * @param isPremium Whether the user has an active premium subscription or trial.
     * @param actionName Label identifying the completed action for logging / audit purposes.
     * @param onDismissOrComplete Lambda invoked when the ad is closed or if the ad is skipped.
     */
    fun showPostActionAd(
        activity: Activity,
        isPremium: Boolean,
        actionName: String = "action_complete",
        onDismissOrComplete: () -> Unit
    ) {
        // 1. Premium users are strictly ad-free
        if (isPremium) {
            onDismissOrComplete()
            return
        }

        // 2. Increment completed actions at this natural transition point
        completedActionsCount++
        runCatching { Log.d(TAG, "Post-action '$actionName' triggered. Total actions count: $completedActionsCount") }

        // 3. Activity validity check
        if (activity.isFinishing || activity.isDestroyed) {
            onDismissOrComplete()
            return
        }

        val ad = rewardedAd
        val now = timeProvider()
        val cooldownPassed = (now - lastAdShowTime) >= COOLDOWN_MILLIS
        val thresholdReached = completedActionsCount >= MIN_ACTIONS_THRESHOLD

        // 4. If ad is cached and pacing requirements are satisfied, display it
        if (ad != null && cooldownPassed && thresholdReached) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    runCatching { Log.d(TAG, "Ad dismissed by user after post-action '$actionName'.") }
                    rewardedAd = null
                    lastAdShowTime = timeProvider()
                    completedActionsCount = 0
                    // Pre-load next ad in the background
                    loadAd(activity.applicationContext)
                    onDismissOrComplete()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    runCatching { Log.w(TAG, "Ad failed to show: ${adError.message}") }
                    rewardedAd = null
                    loadAd(activity.applicationContext)
                    onDismissOrComplete()
                }

                override fun onAdShowedFullScreenContent() {
                    runCatching { Log.d(TAG, "Rewarded Interstitial displayed at natural pause point after '$actionName'.") }
                }
            }

            ad.show(activity) { rewardItem ->
                runCatching { Log.d(TAG, "User earned reward: ${rewardItem.type} amount: ${rewardItem.amount}") }
            }
        } else {
            // Pacing condition not met or ad not ready: proceed smoothly with zero delay
            if (ad == null && !isLoading) {
                loadAd(activity.applicationContext)
            }
            onDismissOrComplete()
        }
    }
}
