package com.fieldmate.app.billing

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
 * FieldMate Pro: the ad-free upgrade, sold through Google Play.
 *
 * Play Console products:
 * - subscription [SUB_ID] with base plans "monthly" and "yearly"
 * - one-time product [LIFETIME_ID]
 *
 * [isPro] is remembered on the phone, so Pro stays ad-free without internet, and is checked
 * again with Google Play every time the app starts (this also restores it on a new phone).
 */
class ProStore(context: Context) {
    companion object {
        const val SUB_ID = "fieldmate_pro"
        const val LIFETIME_ID = "fieldmate_pro_lifetime"
        private val PRO_PRODUCTS = setOf(SUB_ID, LIFETIME_ID)
    }

    /** One thing to buy, as shown on the Pro screen. */
    data class Offer(
        val id: String,
        val price: String,
        val period: Period,
        val details: ProductDetails,
        val offerToken: String?,
    )

    enum class Period { MONTH, YEAR, LIFETIME }

    private val prefs = context.getSharedPreferences("pro", Context.MODE_PRIVATE)
    private val _isPro = MutableStateFlow(prefs.getBoolean("pro", false))
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    private val _offers = MutableStateFlow<List<Offer>>(emptyList())
    val offers: StateFlow<List<Offer>> = _offers.asStateFlow()

    /** A short note for the Pro screen, e.g. "Purchase pending"; null when there is nothing to say. */
    private val _note = MutableStateFlow<String?>(null)
    val note: StateFlow<String?> = _note.asStateFlow()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases ->
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> purchases?.let { handle(it, replaceAll = false) }
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refresh()
                BillingClient.BillingResponseCode.USER_CANCELED -> Unit
                else -> _note.value = "Google Play could not finish the purchase. Please try again."
            }
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    /** Connects to Google Play, then checks what this account owns and loads prices. */
    fun start() {
        if (client.isReady) { refresh(); loadOffers(); return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) { refresh(); loadOffers() }
            }
            override fun onBillingServiceDisconnected() = Unit
        })
    }

    /** Asks Google Play which Pro purchases this account owns. */
    fun refresh() {
        if (!client.isReady) return
        val found = mutableListOf<Purchase>()
        var answered = 0
        var allOk = true
        listOf(BillingClient.ProductType.SUBS, BillingClient.ProductType.INAPP).forEach { type ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) { result, list ->
                synchronized(found) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) found += list else allOk = false
                    answered++
                    // Only turn Pro off when Google Play answered both questions; never on a network error.
                    if (answered == 2 && allOk) handle(found, replaceAll = true)
                    else if (answered == 2) found.takeIf { it.isNotEmpty() }?.let { handle(it, replaceAll = false) }
                }
            }
        }
    }

    private fun handle(purchases: List<Purchase>, replaceAll: Boolean) {
        val pro = purchases.filter { p -> p.products.any { it in PRO_PRODUCTS } }
        val owned = pro.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        owned.filter { !it.isAcknowledged }.forEach { p ->
            // Google refunds purchases that are not acknowledged within 3 days.
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
        }
        if (pro.any { it.purchaseState == Purchase.PurchaseState.PENDING } && owned.isEmpty()) {
            _note.value = "Your payment is pending. Pro turns on as soon as Google Play confirms it."
        }
        if (owned.isNotEmpty()) { setPro(true); _note.value = null }
        else if (replaceAll) setPro(false)
    }

    private fun setPro(on: Boolean) {
        if (_isPro.value == on) return
        prefs.edit().putBoolean("pro", on).apply()
        _isPro.value = on
    }

    private fun loadOffers() {
        val subs = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(SUB_ID).setProductType(BillingClient.ProductType.SUBS).build()
        )).build()
        val inapp = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(LIFETIME_ID).setProductType(BillingClient.ProductType.INAPP).build()
        )).build()
        val collected = mutableListOf<Offer>()
        var answered = 0
        fun done() {
            answered++
            if (answered == 2) _offers.value = collected.sortedBy { it.period.ordinal }
        }
        client.queryProductDetailsAsync(subs) { result, details ->
            synchronized(collected) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) details.productDetailsList.forEach { d ->
                    d.subscriptionOfferDetails.orEmpty()
                        // The plain base plans only; no intro offers here, to keep the screen simple.
                        .filter { it.offerId == null }
                        .forEach { o ->
                            val phase = o.pricingPhases.pricingPhaseList.lastOrNull() ?: return@forEach
                            val period = if (phase.billingPeriod.contains("Y")) Period.YEAR else Period.MONTH
                            collected += Offer(o.basePlanId, phase.formattedPrice, period, d, o.offerToken)
                        }
                }
                done()
            }
        }
        client.queryProductDetailsAsync(inapp) { result, details ->
            synchronized(collected) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) details.productDetailsList.forEach { d ->
                    d.oneTimePurchaseOfferDetails?.let { collected += Offer(d.productId, it.formattedPrice, Period.LIFETIME, d, null) }
                }
                done()
            }
        }
    }

    /** Opens Google Play's purchase sheet for [offer]. */
    fun buy(activity: Activity, offer: Offer) {
        _note.value = null
        val product = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details)
            .apply { offer.offerToken?.let { setOfferToken(it) } }
            .build()
        client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(product)).build())
    }

    /** "Restore purchase": checks Google Play again and reloads prices. */
    fun restore() {
        _note.value = null
        start()
    }
}
