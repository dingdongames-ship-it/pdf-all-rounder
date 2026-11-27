package com.pdfallrounder.app.data.local.referrer

import android.content.Context
import com.pdfallrounder.app.data.local.preferences.ReviewGateStore

/**
 * Ad-source referrer predicate (Play Install Referrer tracking SDK removed).
 */
class InstallReferrerAdSourceDetector(
    @Suppress("UNUSED_PARAMETER") private val context: Context,
    @Suppress("UNUSED_PARAMETER") private val gateStore: ReviewGateStore,
    @Suppress("UNUSED_PARAMETER") private val nowMs: () -> Long = System::currentTimeMillis,
) {
    suspend fun checkAndSuppressIfAdSourced() {
        // Install Referrer tracking SDK removed
    }

    companion object {
        internal val AD_SOURCE_MARKERS: List<String> = listOf(
            "gclid=",
            "dclid=",
            "gbraid=",
            "wbraid=",
            "msclkid=",
            "fbclid=",
            "utm_medium=cpc",
            "utm_medium=ppc",
            "utm_medium=cpm",
            "utm_medium=paid",
            "utm_source=adwords",
            "utm_source=admob",
            "utm_source=facebook",
            "utm_source=applovin",
            "utm_source=unityads",
            "utm_source=ironsource",
            "utm_source=vungle",
            "utm_source=inmobi",
            "utm_source=tapjoy",
            "utm_source=chartboost",
            "adwords",
            "admob",
            "facebook",
            "applovin",
            "unityads",
            "ironsource",
            "vungle",
            "inmobi",
            "click_id",
            "ad_id",
            "tapjoy",
            "chartboost",
        )
    }
}

/**
 * Pure predicate: does [referrer] look like an ad/campaign-driven install?
 */
internal fun isAdSourcedReferrer(
    referrer: String,
    markers: List<String> = InstallReferrerAdSourceDetector.AD_SOURCE_MARKERS,
): Boolean {
    val haystack = referrer.lowercase()
    return markers.any { marker -> haystack.contains(marker.lowercase()) }
}
