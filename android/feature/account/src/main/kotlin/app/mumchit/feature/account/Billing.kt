package app.mumchit.feature.account

import android.app.Activity
import android.content.Context
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.EntitlementSync
import app.mumchit.core.account.PlusProduct
import app.mumchit.core.data.Event
import app.mumchit.core.data.Track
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.NumberFormat
import java.util.Currency
import kotlin.coroutines.resume

/** 상품과 가격. [perMonth]는 1년 상품을 한 달로 나눈 가격이에요. [play]가 없으면 무료 공개 중이라 결제 없이 열어요. */
data class PlusOffer(val product: PlusProduct, val price: String, val perMonth: String?, val priceMicros: Long, val freeTrial: Boolean, val play: PlayOffer?) {
    val open: Boolean get() = play == null
}

/** Play 구매 창을 열 때 필요한 값 */
class PlayOffer(val details: ProductDetails, val token: String)

sealed interface PurchaseEvent {
    data object Done : PurchaseEvent
    data object Canceled : PurchaseEvent
    data object Failed : PurchaseEvent
}

/**
 * Play Billing(개발 스펙 8.4). 로그인했으면 서버가 확인한 뒤에야 acknowledge하고 플러스를 켜요.
 * 로그인 없이 산 경우에는 기기에서 acknowledge하고, 로그인하면 계정에 연결해요.
 * Play Billing Library 9. 결과 형식이 바뀌어도 흔들리지 않게 ktx 대신 콜백 API를 직접 감싸요.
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
                BillingClient.BillingResponseCode.USER_CANCELED -> emit(PurchaseEvent.Canceled)
                else -> emit(PurchaseEvent.Failed)
            }
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        // 연결이 끊기면 다음 호출 때 Play가 다시 연결해요(8.0부터).
        .enableAutoServiceReconnection()
        .build()

    /** 이용자가 구매 창에서 끝낸 결과를 화면에 알리고 이용 기록에 남겨요. */
    private fun emit(e: PurchaseEvent) {
        _events.tryEmit(e)
        Track.log(Event.PURCHASE, "step" to when (e) {
            PurchaseEvent.Done -> "done"
            PurchaseEvent.Canceled -> "canceled"
            PurchaseEvent.Failed -> "failed"
        })
    }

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

    /**
     * 무료 공개 중이면 서버에 적어 둔 가격을 보여줘요. 아니면 서버 products 표의 상품을 Play에서 찾아 가격을 붙이고,
     * 첫 혜택(무료 체험이 있으면 그것)을 써요.
     */
    suspend fun offers(lang: String): List<PlusOffer> {
        val open = runCatching { sync.openOffers(lang) }.getOrDefault(emptyList())
        if (open.isNotEmpty()) return open.map { PlusOffer(it.product, it.price, it.perMonth, it.priceMicros, freeTrial = false, play = null) }
        val products = runCatching { sync.products() }.getOrDefault(emptyList())
        if (products.isEmpty() || !connect()) return emptyList()
        val params = QueryProductDetailsParams.newBuilder().setProductList(products.map {
            QueryProductDetailsParams.Product.newBuilder().setProductId(it.productId).setProductType(BillingClient.ProductType.SUBS).build()
        }).build()
        val details = queryDetails(params)
        return products.mapNotNull { p ->
            val d = details.firstOrNull { it.productId == p.productId } ?: return@mapNotNull null
            val offer = d.subscriptionOfferDetails?.maxByOrNull { o -> o.pricingPhases.pricingPhaseList.size } ?: return@mapNotNull null
            val phases = offer.pricingPhases.pricingPhaseList
            val paid = phases.lastOrNull() ?: return@mapNotNull null
            PlusOffer(p, paid.formattedPrice, perMonth(p, paid.priceAmountMicros, paid.priceCurrencyCode), paid.priceAmountMicros, phases.any { it.priceAmountMicros == 0L }, PlayOffer(d, offer.offerToken))
        }
    }

    private fun perMonth(p: PlusProduct, micros: Long, currency: String): String? = if (!p.period.endsWith("Y")) null else runCatching {
        val money = Currency.getInstance(currency)
        NumberFormat.getCurrencyInstance().apply {
            this.currency = money
            minimumFractionDigits = money.defaultFractionDigits
            maximumFractionDigits = money.defaultFractionDigits
        }.format(micros / 12 / 1_000_000.0)
    }.getOrNull()

    fun buy(activity: Activity, offer: PlusOffer) {
        val product = offer.product.productId.replace('.', '_')
        Track.log(Event.PURCHASE, "step" to "start", "product" to product)
        val play = offer.play
        if (play == null) {
            scope.launch {
                val ok = sync.startOpen(offer.product.productId)
                _events.tryEmit(if (ok) PurchaseEvent.Done else PurchaseEvent.Failed)
                Track.log(Event.PURCHASE, "step" to if (ok) "open" else "failed", "product" to product)
            }
            return
        }
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(play.details).setOfferToken(play.token).build(),
        )).build()
        client.launchBillingFlow(activity, params)
    }

    /** 앱을 열 때: 기기의 구독을 확인하고, 로그인했으면 계정에 연결해요. 그다음 권한을 새로 받아요. */
    fun restore() = scope.launch {
        if (connect()) {
            // 조회에 실패하면(null) 기기에 기억한 상품을 지우지 않아요. 일시적인 오류로 플러스가 꺼지면 안 돼요.
            val purchases = queryPurchases()
            if (purchases != null) {
                val active = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                active.forEach { handle(it, fromFlow = false) }
                if (active.isEmpty()) sync.setLocalProduct(null)
            }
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
            if (fromFlow) emit(PurchaseEvent.Failed)
            return
        }
        if (!purchase.isAcknowledged) acknowledge(purchase.purchaseToken)
        if (!account.isLoggedIn) runCatching { sync.refresh() }
        if (fromFlow) emit(PurchaseEvent.Done)
    }

    private suspend fun queryDetails(params: QueryProductDetailsParams): List<ProductDetails> = suspendCancellableCoroutine { cont ->
        client.queryProductDetailsAsync(params) { result, details ->
            val list = if (result.responseCode == BillingClient.BillingResponseCode.OK) details.productDetailsList else emptyList()
            if (cont.isActive) cont.resume(list)
        }
    }

    /** 구독 목록. 실패하면 null이에요. */
    private suspend fun queryPurchases(): List<Purchase>? = suspendCancellableCoroutine { cont ->
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (cont.isActive) cont.resume(if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases else null)
        }
    }

    private suspend fun acknowledge(token: String): Boolean = suspendCancellableCoroutine { cont ->
        client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()) { result ->
            if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
        }
    }

    companion object {
        @Volatile private var instance: Billing? = null
        fun get(context: Context): Billing =
            instance ?: synchronized(this) { instance ?: Billing(context.applicationContext).also { instance = it } }
    }
}
