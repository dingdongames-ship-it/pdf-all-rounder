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
        const val SUB_MONTHLY_DISCOUNTED = "premium_monthly_discounted"
        const val SUB_YEARLY_DISCOUNTED = "premium_yearly_discounted"
        
        const val YEARLY_PRICE = "₹5,100.00/year"
        const val MONTHLY_PRICE = "₹990.00/month"

        // First-time launch offer: yearly 90% OFF, monthly 70% OFF.
        const val YEARLY_PRICE_DISCOUNTED = "₹510.00/year"
        const val MONTHLY_PRICE_DISCOUNTED = "₹297.00/month"
        const val YEARLY_DISCOUNT = "90% OFF"
        const val MONTHLY_DISCOUNT = "70% OFF"
        const val FIRST_TIME_DISCOUNT = "90% OFF"

        // Returning-user badge (regular annual savings vs monthly).
        const val YEARLY_PRICE_FULL_DISCOUNT = "58% OFF"

        // First-500 launch promo: 100% OFF (free) for first-time installs only.
        // NOTE: a hard global cap of 500 redemptions cannot be enforced purely
        // client-side (each install has its own DataStore). Set this flag to
        // false once 500 users have claimed it, or enforce the cap server-side
        // / via Play Console promo codes for a strict limit.
        const val FIRST_500_PROMO_ACTIVE = true
        const val FIRST_500_DISCOUNT = "100% OFF"
        const val FIRST_500_PRICE = "Free"
    }

    private val keyPremium = booleanPreferencesKey("is_premium")
    private val keyTrialStartedAt = longPreferencesKey("trial_started_at")
    private val keyHasPurchasedBefore = booleanPreferencesKey("has_purchased_before")
    private val keyFirst500Claimed = booleanPreferencesKey("first_500_claimed")

    /** Whether the user has an active paid subscription. */
    val isPremium: Flow<Boolean> =
        context.premiumDataStore.data.map { it[keyPremium] ?: false }

    /** Whether the user is eligible for the first-time launch discount. */
    val isEligibleForFirstTimeDiscount: Flow<Boolean> =
        context.premiumDataStore.data.map { data ->
            val hasPurchased = data[keyHasPurchasedBefore] ?: false
            val trialStarted = data[keyTrialStartedAt] != null
            !hasPurchased && !trialStarted
        }

    /**
     * Whether the first-500 100% OFF promo is still available for this user:
     * the promo must be switched on, the user must be a first-time user, and
     * they must not have already claimed it.
     */
    val isFirst500PromoAvailable: Flow<Boolean> =
        context.premiumDataStore.data.map { data ->
            FIRST_500_PROMO_ACTIVE &&
                !(data[keyHasPurchasedBefore] ?: false) &&
                (data[keyTrialStartedAt] == null) &&
                !(data[keyFirst500Claimed] ?: false)
        }

    /** Records that the user claimed the first-500 100% OFF promo (free access). */
    suspend fun claimFirst500Promo() {
        context.premiumDataStore.edit {
            it[keyFirst500Claimed] = true
            it[keyPremium] = true
            it[keyHasPurchasedBefore] = true
        }
    }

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
        context.premiumDataStore.edit { 
            it[keyPremium] = true
            it[keyHasPurchasedBefore] = true
        }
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
