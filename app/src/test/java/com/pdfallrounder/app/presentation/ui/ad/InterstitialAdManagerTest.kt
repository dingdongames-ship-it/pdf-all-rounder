package com.pdfallrounder.app.presentation.ui.ad

import android.app.Activity
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [InterstitialAdManager] ensuring strict compliance with
 * Google Play's Disruptive Ads Policy and pacing constraints.
 */
class InterstitialAdManagerTest {

    @Test
    fun canShowAd_whenUserIsPremium_returnsFalse() {
        val canShow = InterstitialAdManager.canShowAd(isPremium = true)
        assertFalse("Premium users must NEVER be shown interstitial ads", canShow)
    }

    @Test
    fun showPostActionAd_whenUserIsPremium_invokesCompletionImmediately() {
        val mockActivity = mockk<Activity>(relaxed = true) {
            every { isFinishing } returns false
            every { isDestroyed } returns false
        }

        var completed = false
        InterstitialAdManager.showPostActionAd(
            activity = mockActivity,
            isPremium = true,
            actionName = "test_premium_save"
        ) {
            completed = true
        }

        assertTrue("Completion callback must execute immediately for premium users", completed)
    }

    @Test
    fun showPostActionAd_whenActivityIsFinishing_invokesCompletionImmediately() {
        val mockActivity = mockk<Activity>(relaxed = true) {
            every { isFinishing } returns true
            every { isDestroyed } returns false
        }

        var completed = false
        InterstitialAdManager.showPostActionAd(
            activity = mockActivity,
            isPremium = false,
            actionName = "test_finishing_activity"
        ) {
            completed = true
        }

        assertTrue("Completion callback must execute immediately when activity is finishing", completed)
    }

    @Test
    fun showPostActionAd_whenAdNotLoaded_failsOpenAndInvokesCompletionImmediately() {
        val mockActivity = mockk<Activity>(relaxed = true) {
            every { isFinishing } returns false
            every { isDestroyed } returns false
        }

        var completed = false
        InterstitialAdManager.showPostActionAd(
            activity = mockActivity,
            isPremium = false,
            actionName = "test_fail_open"
        ) {
            completed = true
        }

        assertTrue("Workflow must never block even when ad is not ready or during cooldown", completed)
    }
}
