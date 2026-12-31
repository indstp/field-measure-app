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
 * "Remove ads", the only thing FieldMate sells, through Google Play. Every feature is free for everyone.
 * "Pro" is only the name in the code and of the Play product; people never see it.
 *
 * Play Console product: subscription [SUB_ID] with base plans "monthly" and "yearly".
 *
 * [isPro] is remembered on the phone, so Pro stays ad-free without internet, and is checked
 * again with Google Play every time the app starts (this also restores it on a new phone).
 */
class ProStore(context: Context) {
    companion object {
        const val SUB_ID = "fieldmate_pro"
        private val PRO_PRODUCTS = setOf(SUB_ID)
    }

    /** One thing to buy, as shown on the Pro screen. */
    data class Offer(
        val id: String,
        val price: String,
        val period: Period,
        val details: ProductDetails,
        val offerToken: String?,
        val priceMicros: Long,
        val currency: String,
    )

    enum class Period { MONTH, YEAR }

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
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        client.queryPurchasesAsync(params) { result, list ->
            // Only turn Pro off when Google Play answered; never on a network error.
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(list, replaceAll = true)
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
            _note.value = "Your payment is pending. The ads go away as soon as Google Play confirms it."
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
        client.queryProductDetailsAsync(subs) { result, details ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            _offers.value = details.productDetailsList.flatMap { d ->
                d.subscriptionOfferDetails.orEmpty()
                    // The plain base plans only; no intro offers here, to keep the screen simple.
                    .filter { it.offerId == null }
                    .mapNotNull { o ->
                        val phase = o.pricingPhases.pricingPhaseList.lastOrNull() ?: return@mapNotNull null
                        val period = if (phase.billingPeriod.contains("Y")) Period.YEAR else Period.MONTH
                        Offer(o.basePlanId, phase.formattedPrice, period, d, o.offerToken, phase.priceAmountMicros, phase.priceCurrencyCode)
                    }
            }.sortedBy { it.period.ordinal }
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
