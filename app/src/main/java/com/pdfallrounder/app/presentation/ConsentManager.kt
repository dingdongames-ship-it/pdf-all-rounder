package com.pdfallrounder.app.presentation

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.pdfallrounder.app.presentation.ui.ad.InterstitialAdManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ad consent (Google UMP) and AdMob start-up.
 *
 * No ad is requested until UMP says ads may be requested: in the EEA, UK and Switzerland that
 * means after the user answered the consent form; elsewhere UMP allows ads straight away.
 * A consent error never turns ads on. The answer from the previous session is used
 * immediately, so returning users see ads without waiting for the network.
 */
object ConsentManager {

    private const val TAG = "ConsentManager"

    private val _canRequestAds = MutableStateFlow(false)
    /** True once ads may be requested; banners and interstitials watch this. */
    val canRequestAdsFlow: StateFlow<Boolean> = _canRequestAds.asStateFlow()
    val canRequestAds: Boolean get() = _canRequestAds.value

    private val _privacyOptionsRequired = MutableStateFlow(false)
    /** True when the user must be offered a way to change consent (Settings shows an entry). */
    val privacyOptionsRequiredFlow: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private val mobileAdsStarted = AtomicBoolean(false)

    /** Call from the launcher activity's onCreate. Shows the consent form only if required. */
    fun requestConsent(activity: Activity) {
        val consentInformation = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false) // Not directed at children
            .build()

        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    if (formError != null) Log.w(TAG, "Consent form error: ${formError.message}")
                    update(activity, consentInformation)
                }
            },
            { requestError ->
                // Keep whatever consent is already stored; never assume a yes.
                Log.w(TAG, "Consent info update failed: ${requestError.message}")
                update(activity, consentInformation)
            }
        )

        // Consent given in an earlier session: start ads now, in parallel with the refresh.
        update(activity, consentInformation)
    }

    /** Re-open the consent form ("Privacy choices" in Settings). */
    fun showPrivacyOptionsForm(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            if (formError != null) Log.w(TAG, "Privacy options error: ${formError.message}")
            update(activity, UserMessagingPlatform.getConsentInformation(activity))
        }
    }

    private fun update(activity: Activity, info: ConsentInformation) {
        _privacyOptionsRequired.value =
            info.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        val allowed = info.canRequestAds()
        if (allowed) startMobileAds(activity.applicationContext)
        _canRequestAds.value = allowed
    }

    private fun startMobileAds(context: Context) {
        if (!mobileAdsStarted.compareAndSet(false, true)) return
        CoroutineScope(Dispatchers.IO).launch {
            // Initialising on a background thread keeps it off app start-up.
            MobileAds.initialize(context) {}
            withContext(Dispatchers.Main) { InterstitialAdManager.loadAd(context) }
        }
    }
}
