package com.pdfallrounder.app.data.premium

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.premiumDataStore by preferencesDataStore(name = "premium_store")

/**
 * Persists the user's premium entitlement (purchased subscription or trial)
 * in a small DataStore. In production the source of truth is Play Billing
 * ([BillingManager]); this repository keeps a local mirror so the UI can
 * gate features instantly and survive process restarts.
 */
class PremiumRepository(private val context: Context) {

    companion object {
        const val TRIAL_DAYS = 3L
        const val SUB_MONTHLY = "premium_monthly"
        const val SUB_YEARLY = "premium_yearly"
        const val YEARLY_PRICE = "₹5,100.00/year"
        const val MONTHLY_PRICE = "₹990.00/month"
        const val YEARLY_DISCOUNT = "58% OFF"
    }

    private val keyPremium = booleanPreferencesKey("is_premium")
    private val keyTrialStartedAt = longPreferencesKey("trial_started_at")

    /** Whether the user has an active paid subscription. */
    val isPremium: Flow<Boolean> =
        context.premiumDataStore.data.map { it[keyPremium] ?: false }

    /** Whether the 3-day trial is active (started and not expired). */
    val trialActive: Flow<Boolean> =
        context.premiumDataStore.data.map { data ->
            val started = data[keyTrialStartedAt] ?: 0L
            started > 0L && System.currentTimeMillis() - started < TRIAL_DAYS * 24 * 60 * 60 * 1000L
        }

    /** Combined gate: paid premium OR active trial. */
    val isPremiumOrTrial: Flow<Boolean> =
        combine(isPremium, trialActive) { premium, trial -> premium || trial }

    /** Grant full premium (called by the billing listener on a successful purchase). */
    suspend fun unlockPremium() {
        context.premiumDataStore.edit { it[keyPremium] = true }
    }

    /** Whether a trial has ever been started (regardless of expiry). */
    suspend fun hasStartedTrial(): Boolean =
        context.premiumDataStore.data.first()[keyTrialStartedAt] != null

    /**
     * Start the 3-day free trial. Returns false if a trial has already been used.
     */
    suspend fun startTrial(): Boolean {
        val started = context.premiumDataStore.data.first()[keyTrialStartedAt]
        if (started != null && started > 0L) return false
        context.premiumDataStore.edit { it[keyTrialStartedAt] = System.currentTimeMillis() }
        return true
    }
}
