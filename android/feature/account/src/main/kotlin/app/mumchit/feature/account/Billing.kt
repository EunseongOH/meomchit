package app.mumchit.feature.account

import android.app.Activity
import android.content.Context
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.EntitlementSync
import app.mumchit.core.account.PlusProduct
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
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** 상품과 Play가 알려준 가격 */
data class PlusOffer(val product: PlusProduct, val details: ProductDetails, val offerToken: String, val price: String, val priceMicros: Long, val freeTrial: Boolean)

sealed interface PurchaseEvent {
    data object Done : PurchaseEvent
    data object Canceled : PurchaseEvent
    data object Failed : PurchaseEvent
}

/**
 * Play Billing(개발 스펙 8.4). 로그인했으면 서버가 확인한 뒤에야 acknowledge하고 플러스를 켜요.
 * 로그인 없이 산 경우에는 기기에서 acknowledge하고, 로그인하면 계정에 연결해요.
 */
class Billing private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val account = AccountRepository.get(context)
    private val sync = EntitlementSync.get(context)
    private val _events = MutableSharedFlow<PurchaseEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PurchaseEvent> = _events

    private val client = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> scope.launch { purchases.orEmpty().forEach { handle(it, fromFlow = true) } }
                BillingClient.BillingResponseCode.USER_CANCELED -> _events.tryEmit(PurchaseEvent.Canceled)
                else -> _events.tryEmit(PurchaseEvent.Failed)
            }
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    /** 서버 products 표의 상품을 Play에서 찾아 가격을 붙여요. 첫 혜택(무료 체험이 있으면 그것)을 써요. */
    suspend fun offers(): List<PlusOffer> {
        val products = runCatching { sync.products() }.getOrDefault(emptyList())
        if (products.isEmpty() || !connect()) return emptyList()
        val params = QueryProductDetailsParams.newBuilder().setProductList(products.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it.productId).setProductType(BillingClient.ProductType.SUBS).build()
        }).build()
        val details = client.queryProductDetails(params).productDetailsList.orEmpty()
        return products.mapNotNull { p ->
            val d = details.firstOrNull { it.productId == p.productId } ?: return@mapNotNull null
            val offer = d.subscriptionOfferDetails?.maxByOrNull { o -> o.pricingPhases.pricingPhaseList.size } ?: return@mapNotNull null
            val phases = offer.pricingPhases.pricingPhaseList
            val paid = phases.lastOrNull() ?: return@mapNotNull null
            PlusOffer(p, d, offer.offerToken, paid.formattedPrice, paid.priceAmountMicros, phases.any { it.priceAmountMicros == 0L })
        }
    }

    fun buy(activity: Activity, offer: PlusOffer) {
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details).setOfferToken(offer.offerToken).build(),
        )).build()
        client.launchBillingFlow(activity, params)
    }

    /** 앱을 열 때: 기기의 구독을 확인하고, 로그인했으면 계정에 연결해요. 그다음 권한을 새로 받아요. */
    fun restore() = scope.launch {
        if (connect()) {
            val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build())
            val active = result.purchasesList.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            active.forEach { handle(it, fromFlow = false) }
            if (active.isEmpty()) sync.setLocalProduct(null)
        }
        runCatching { sync.refresh() }
    }

    private suspend fun handle(purchase: Purchase, fromFlow: Boolean) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val productId = purchase.products.firstOrNull() ?: return
        sync.setLocalProduct(productId)
        val verified = if (account.isLoggedIn) {
            runCatching { account.verifyPurchase(purchase.purchaseToken, productId) }
                .onSuccess { e -> e?.let(sync::apply) }
                .isSuccess
        } else true
        if (!verified) {
            if (fromFlow) _events.tryEmit(PurchaseEvent.Failed)
            return
        }
        if (!purchase.isAcknowledged) {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build())
        }
        if (!account.isLoggedIn) runCatching { sync.refresh() }
        if (fromFlow) _events.tryEmit(PurchaseEvent.Done)
    }

    companion object {
        @Volatile private var instance: Billing? = null
        fun get(context: Context): Billing =
            instance ?: synchronized(this) { instance ?: Billing(context.applicationContext).also { instance = it } }
    }
}
