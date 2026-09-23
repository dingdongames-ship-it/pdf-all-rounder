package com.pdfallrounder.app.data.premium

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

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
    private val onPremiumUnlocked: () -> Unit
) {

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
                purchases.forEach { purchase ->
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        onPremiumUnlocked()
                    }
                }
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
                    if (pendingRestore) {
                        pendingRestore = false
                        queryOwnedSubs()
                    }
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
        billingClient.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(product)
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
        ) { _, purchases ->
            if (purchases.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }) {
                onPremiumUnlocked()
            }
        }
    }

    /** Mark the connection dead so subsequent attempts reconnect. */
    fun disconnect() {
        if (billingClient.isReady) billingClient.endConnection()
        isConnected = false
    }
}
