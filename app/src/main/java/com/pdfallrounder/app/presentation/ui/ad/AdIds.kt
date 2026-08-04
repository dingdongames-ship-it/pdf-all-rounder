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

    /** Google's official test banner ad unit. */
    const val TEST_BANNER_AD_UNIT = "ca-app-pub-3940256099942544/6300978111"

    /** Production banner ad unit — TODO: replace with your real ID before release. */
    const val BANNER_AD_UNIT = TEST_BANNER_AD_UNIT
}
