package com.pdfallrounder.app.presentation.ui.ad

/**
 * AdMob identifiers for the free tier.
 *
 * These are Google's official TEST IDs so banners render safely without a
 * live AdMob account. BEFORE PRODUCTION RELEASE, replace them with the real
 * IDs from your AdMob console (apps.google.com/admob):
 *
 *  - App ID:      AndroidManifest.xml meta-data
 *                 "com.google.android.gms.ads.APPLICATION_ID"
 *  - Banner unit: [BANNER_AD_UNIT] (AdMob console -> Ad units -> Create ad unit)
 *
 * Keep test IDs in place for development builds — real IDs crash a dev build
 * until the app is registered in AdMob.
 */
object AdIds {

    /** Google's official test banner ad unit — safe for development builds. */
    const val TEST_BANNER_AD_UNIT = "ca-app-pub-3940256099942544/6300978111"

    /**
     * ⚠️ YOUR REAL PRODUCTION BANNER AD UNIT.
     * Paste it from AdMob console -> App -> Ad units -> Banner.
     * Format: ca-app-pub-XXXXXXXXXXXXXXXX/YYYYYYYYYY
     * Leave empty ("") to keep using the TEST unit in development.
     */
    const val PRODUCTION_BANNER_AD_UNIT = "ca-app-pub-8970544529928890/8911252079"

    /**
     * The ad unit actually served: falls back to the Google test unit until
     * [PRODUCTION_BANNER_AD_UNIT] is filled in. The production swap is exactly
     * ONE paste here + the manifest APPLICATION_ID below.
     * (Plain `val` — ifEmpty() is not a compile-time constant.)
     */
    val BANNER_AD_UNIT: String =
        PRODUCTION_BANNER_AD_UNIT.ifEmpty { TEST_BANNER_AD_UNIT }
}
