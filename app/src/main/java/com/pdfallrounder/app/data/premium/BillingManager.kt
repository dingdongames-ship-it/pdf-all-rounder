package com.pdfallrounder.app.data.premium

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps Play Billing for the premium subscriptions.
 *
 * In production the [onPremiumUnlocked] callback fires from the purchase
 * listener. On devices without Play (emulators, sideload builds) the client
 * fails to connect, so [launchPurchase] falls back to a direct
 * [PremiumRepository.unlockPremium] — this keeps the app fully functional
 * during development and testing without a live product setup.
 */
class BillingManager(
    private val context: Context,
    private val premiumRepository: PremiumRepository,
    /** Called when Play reports that no subscription is active any more (cancelled / expired / refunded). */
    private val onPremiumExpired: () -> Unit = {},
    private val onPremiumUnlocked: () -> Unit
) {

    /** Localised price of one subscription's base plan, exactly as Google Play reports it. */
    data class PlanPrice(
        val formatted: String,
        val micros: Long,
        val currency: String,
        /** ISO-8601 billing period, e.g. "P1M" or "P1Y". */
        val period: String
    )

    private val _prices = MutableStateFlow<Map<String, PlanPrice>>(emptyMap())
    /** Real prices from Play, keyed by product id. Empty until product details load. */
    val prices: StateFlow<Map<String, PlanPrice>> = _prices.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
                purchases.forEach { purchase -> handlePurchase(purchase) }
            }
        }
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .build()

    /** Whether the Play connection is live (false on emulators / without Play). */
    var isConnected = false
        private set

    /** Product details cache for the paywall price cards.
     *  Uses a synchronized map because billing callbacks run on Binder threads
     *  while UI reads happen on the main thread. */
    val productDetails: MutableMap<String, ProductDetails> =
        java.util.Collections.synchronizedMap(mutableMapOf())

    /** Set when restore was requested before billing connected. */
    private var pendingRestore = false

    /** Connect to Play Billing asynchronously. Safe to call repeatedly. */
    fun connect() {
        if (billingClient.isReady) {
            isConnected = true
            if (pendingRestore) {
                pendingRestore = false
                queryOwnedSubs()
            }
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                isConnected = result.responseCode == BillingClient.BillingResponseCode.OK
                if (isConnected) {
                    queryProducts()
                    // Sync entitlement with Play on every connection (renewals, cancellations, refunds).
                    pendingRestore = false
                    queryOwnedSubs()
                }
            }

            override fun onBillingServiceDisconnected() {
                isConnected = false
            }
        })
    }

    private fun queryProducts() {
        val products = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PremiumRepository.SUB_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PremiumRepository.SUB_YEARLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PremiumRepository.SUB_MONTHLY_DISCOUNTED)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PremiumRepository.SUB_YEARLY_DISCOUNTED)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        billingClient.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(products).build()
        ) { _, result ->
            productDetails.clear()
            result.productDetailsList.forEach { productDetails[it.productId] = it }
            _prices.value = productDetails.values.mapNotNull { pd ->
                val offer = baseOffer(pd) ?: return@mapNotNull null
                // The last pricing phase of a base plan is its recurring price.
                val phase = offer.pricingPhases.pricingPhaseList.lastOrNull() ?: return@mapNotNull null
                pd.productId to PlanPrice(phase.formattedPrice, phase.priceAmountMicros, phase.priceCurrencyCode, phase.billingPeriod)
            }.toMap()
        }
    }

    /** Prefer the base plan (no offer id); otherwise the first offer Play returns. */
    private fun baseOffer(pd: ProductDetails): ProductDetails.SubscriptionOfferDetails? {
        val offers = pd.subscriptionOfferDetails ?: return null
        return offers.firstOrNull { it.offerId == null } ?: offers.firstOrNull()
    }

    /**
     * Grant premium for a completed purchase and acknowledge it. Google Play refunds
     * purchases that are not acknowledged within three days.
     */
    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return // pending: wait
        onPremiumUnlocked()
        if (!purchase.isAcknowledged) {
            billingClient.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
            ) { result ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    android.util.Log.w("BillingManager", "Acknowledge failed: ${result.responseCode}")
                }
            }
        }
    }

    /**
     * Launch the purchase flow for [productId].
     *
     * When billing isn't connected the fallback to a local unlock is strictly
     * DEBUG-only — a real device with a failed Play connection must never
     * grant premium without payment.
     */
    fun launchPurchase(activity: Activity, productId: String) {
        if (!isConnected) {
            if (com.pdfallrounder.app.BuildConfig.DEBUG) {
                activity.runOnUiThread { onPremiumUnlocked() }
            } else {
                android.util.Log.w("BillingManager", "Billing unavailable — purchase blocked")
            }
            return
        }
        val product = productDetails[productId] ?: return
        // Subscriptions must be bought through a specific offer token (Billing Library 5+).
        val offerToken = baseOffer(product)?.offerToken ?: return
        billingClient.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(product)
                            .setOfferToken(offerToken)
                            .build()
                    )
                )
                .build()
        )
    }

    /**
     * Restore an existing active subscription: queries owned subscriptions and
     * unlocks premium if any is in the PURCHASED state. If the client hasn't
     * connected yet the query is deferred until setup finishes.
     */
    fun restorePurchases() {
        if (!isConnected) {
            pendingRestore = true
            connect()
            return
        }
        queryOwnedSubs()
    }

    private fun queryOwnedSubs() {
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        ) { result, purchases ->
            // Only trust a successful answer; never revoke on network or service errors.
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            val active = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            if (active.isNotEmpty()) active.forEach { handlePurchase(it) } else onPremiumExpired()
        }
    }

    /** Mark the connection dead so subsequent attempts reconnect. */
    fun disconnect() {
        if (billingClient.isReady) billingClient.endConnection()
        isConnected = false
    }
}
