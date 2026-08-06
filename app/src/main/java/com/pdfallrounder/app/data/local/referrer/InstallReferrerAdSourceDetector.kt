package com.pdfallrounder.app.data.local.referrer

import android.content.Context
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.pdfallrounder.app.data.local.preferences.ReviewGateStore
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * FR-009 ad-click suppression: detects installs that originated from an ad or
 * campaign click (Play policy — never request a review from such users) and
 * permanently suppresses review prompts for them.
 *
 * The Play Install Referrer API is only meaningful on a fresh Play-installed
 * app, so the check is performed once (first launch, [launchCount] == 1) and is
 * best-effort: any failure (service unavailable, unsupported Play version,
 * non-Play install) silently no-ops and leaves suppression off. The install
 * referrer string is read and discarded; ad/campaign markers are matched by
 * [isAdSourcedReferrer], which is pure and unit-testable.
 */
class InstallReferrerAdSourceDetector(
    private val context: Context,
    private val gateStore: ReviewGateStore,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {

    /**
     * Read the install referrer once and, if it indicates an ad-driven install,
     * persist [ReviewGateStore.setSuppressForever]. Runs on [Dispatchers.IO];
     * never throws. Cancellation propagates (structured concurrency).
     */
    suspend fun checkAndSuppressIfAdSourced() = withContext(Dispatchers.IO) {
        try {
            val referrer = readInstallReferrer() ?: return@withContext
            if (isAdSourcedReferrer(referrer)) {
                gateStore.setSuppressForever(nowMs())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best-effort: unavailable service, unsupported Play version, etc.
        }
    }

    /**
     * Connect to the install-referrer service and return the raw referrer
     * string, or null if unavailable. The connection is always closed:
     * [InstallReferrerClient.endConnection] runs in a [finally] that covers the
     * timeout path ([REFERRER_TASK_TIMEOUT_MS]) and external cancellation, not
     * just the binder-callback paths (Constitution IV).
     */
    private suspend fun readInstallReferrer(): String? {
        val client = runCatching {
            InstallReferrerClient.newBuilder(context.applicationContext).build()
        }.getOrNull() ?: return null
        return try {
            withTimeout(REFERRER_TASK_TIMEOUT_MS) { awaitReferrer(client) }
        } catch (e: TimeoutCancellationException) {
            null
        } finally {
            runCatching { client.endConnection() }
        }
    }

    private suspend fun awaitReferrer(client: InstallReferrerClient): String? =
        suspendCancellableCoroutine { cont ->
            runCatching {
                client.startConnection(object : InstallReferrerStateListener {
                    override fun onInstallReferrerSetupFinished(responseCode: Int) {
                        val referrer = when (responseCode) {
                            InstallReferrerClient.InstallReferrerResponse.OK ->
                                runCatching { client.installReferrer.installReferrer }.getOrNull()
                            else -> null
                        }
                        if (cont.isActive) cont.resume(referrer)
                    }

                    override fun onInstallReferrerServiceDisconnected() {
                        // Service died — treat as unavailable.
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }

    companion object {
        /** Upper bound on waiting for the referrer-service callback (Constitution IV). */
        internal const val REFERRER_TASK_TIMEOUT_MS = 30_000L

        /**
         * Substrings that indicate a paid ad/campaign-driven install. Matches
         * Google click IDs, paid UTM mediums, and well-known ad-network
         * identifiers. Deliberately avoids blanket `utm_source`/`utm_campaign`
         * matches so organic installs (utm_source=organic, play_store, etc.)
         * are never suppressed.
         */
        internal val AD_SOURCE_MARKERS: List<String> = listOf(
            "gclid=",        // Google Ads click ID
            "dclid=",        // DoubleClick click ID
            "gbraid=",       // Google Ads (web-to-app)
            "wbraid=",       // Google Ads (web-to-app)
            "msclkid=",      // Microsoft Ads click ID
            "fbclid=",       // Meta/Facebook click ID
            "utm_medium=cpc",// cost-per-click
            "utm_medium=ppc",// pay-per-click
            "utm_medium=cpm",// cost-per-mille
            "utm_medium=paid",// paid traffic
            "utm_source=adwords",   // Google Ads
            "utm_source=admob",     // AdMob campaigns
            "utm_source=facebook",  // Meta ads
            "utm_source=applovin",  // AppLovin
            "utm_source=unityads",  // Unity Ads
            "utm_source=ironsource",// ironSource
            "utm_source=vungle",    // Vungle
            "utm_source=inmobi",    // InMobi
            "utm_source=tapjoy",    // Tapjoy
            "utm_source=chartboost",// Chartboost
            "adwords",     // Google Ads
            "admob",       // AdMob campaigns
            "facebook",    // Meta ads
            "applovin",    // AppLovin
            "unityads",    // Unity Ads
            "ironsource",  // ironSource
            "vungle",      // Vungle
            "inmobi",      // InMobi
            "click_id",    // generic click-id param
            "ad_id",       // generic ad-id param
            "tapjoy",      // Tapjoy
            "chartboost",  // Chartboost
        )
    }
}

/**
 * Pure predicate: does [referrer] look like an ad/campaign-driven install?
 * Case-insensitive substring match against [markers]. Unit-tested directly.
 */
internal fun isAdSourcedReferrer(
    referrer: String,
    markers: List<String> = InstallReferrerAdSourceDetector.AD_SOURCE_MARKERS,
): Boolean {
    val haystack = referrer.lowercase()
    return markers.any { marker -> haystack.contains(marker.lowercase()) }
}
