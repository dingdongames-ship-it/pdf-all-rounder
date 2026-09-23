package com.pdfallrounder.app.presentation.ui.ad

/**
 * AdMob identifiers for PDF All Rounder.
 *
 * Configured with live AdMob production IDs:
 *  - App ID: ca-app-pub-8970544529928890~4800616677 (in AndroidManifest.xml)
 *  - Banner unit: [PRODUCTION_BANNER_AD_UNIT]
 *  - Rewarded interstitial unit: [PRODUCTION_REWARDED_INTERSTITIAL_AD_UNIT]
 */
object AdIds {

    /** Google's official test banner ad unit — safe for development builds. */
    const val TEST_BANNER_AD_UNIT = "ca-app-pub-3940256099942544/6300978111"

    /** Production banner ad unit: Main Banner. */
    const val PRODUCTION_BANNER_AD_UNIT = "ca-app-pub-8970544529928890/8911252079"

    /** Banner unit served. */
    val BANNER_AD_UNIT: String =
        PRODUCTION_BANNER_AD_UNIT.ifEmpty { TEST_BANNER_AD_UNIT }

    /** Google's official test rewarded interstitial ad unit. */
    const val TEST_REWARDED_INTERSTITIAL_AD_UNIT = "ca-app-pub-3940256099942544/5354046379"

    /** Production rewarded interstitial ad unit: Rewarded interstitial 1. */
    const val PRODUCTION_REWARDED_INTERSTITIAL_AD_UNIT = "ca-app-pub-8970544529928890/1716107541"

    /** Rewarded interstitial unit served. */
    val REWARDED_INTERSTITIAL_AD_UNIT: String =
        PRODUCTION_REWARDED_INTERSTITIAL_AD_UNIT.ifEmpty { TEST_REWARDED_INTERSTITIAL_AD_UNIT }

    /** Legacy test interstitial ad unit. */
    const val TEST_INTERSTITIAL_AD_UNIT = "ca-app-pub-3940256099942544/1033173712"

    /** Production interstitial ad unit (mapped to rewarded interstitial). */
    const val PRODUCTION_INTERSTITIAL_AD_UNIT = PRODUCTION_REWARDED_INTERSTITIAL_AD_UNIT

    /** Alias for backward compatibility. */
    val INTERSTITIAL_AD_UNIT: String = REWARDED_INTERSTITIAL_AD_UNIT
}
