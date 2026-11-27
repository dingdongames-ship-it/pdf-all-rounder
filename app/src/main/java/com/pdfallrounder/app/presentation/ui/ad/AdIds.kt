package com.pdfallrounder.app.presentation.ui.ad

import com.pdfallrounder.app.BuildConfig

/**
 * AdMob ad unit IDs for PDF All Rounder.
 *
 * Debug builds always use Google's official test units, so tapping ads while developing can
 * never count as invalid traffic on the live AdMob account. Release builds use the live units.
 */
object AdIds {

    // ── Google's official test units ──
    const val TEST_BANNER_AD_UNIT = "ca-app-pub-3940256099942544/9214589741" // adaptive banner
    const val TEST_INTERSTITIAL_AD_UNIT = "ca-app-pub-3940256099942544/1033173712"

    // ── Live units (AdMob → Apps → PDF All Rounder → Ad units) ──
    /** "Main Banner". */
    const val PRODUCTION_BANNER_AD_UNIT = "ca-app-pub-8970544529928890/8911252079"

    /**
     * Live INTERSTITIAL unit. Leave empty until one is created in AdMob: release builds then
     * show banners only. Do not paste a rewarded-interstitial unit here; that format needs an
     * opt-in intro screen and a real reward.
     */
    const val PRODUCTION_INTERSTITIAL_AD_UNIT = ""

    val BANNER_AD_UNIT: String =
        if (BuildConfig.DEBUG) TEST_BANNER_AD_UNIT else PRODUCTION_BANNER_AD_UNIT

    /** Null when no live interstitial unit is configured for this build. */
    val INTERSTITIAL_AD_UNIT: String? =
        if (BuildConfig.DEBUG) TEST_INTERSTITIAL_AD_UNIT
        else PRODUCTION_INTERSTITIAL_AD_UNIT.ifEmpty { null }
}
