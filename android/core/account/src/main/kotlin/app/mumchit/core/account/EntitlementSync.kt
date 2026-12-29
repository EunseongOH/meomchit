package app.mumchit.core.account

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.model.entitlement.Entitlements
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val Context.billingStore by preferencesDataStore(name = "billing")

/** 무료 공개 중인 상품과 화면에 보여 줄 가격(서버 product_prices 표) */
data class OpenOffer(val product: PlusProduct, val price: String, val perMonth: String?, val priceMicros: Long)

/** Play 상품 하나(서버 products 표) */
data class PlusProduct(val productId: String, val planId: String, val period: String, val trialDays: Int)

/**
 * 기능 권한을 서버에서 새로 받아요(개발 스펙 8.4, 8.7).
 * 로그인했으면 my_entitlements, 로그인 없이 산 구매나 무료 공개로 시작한 것이 있으면 그 상품의 요금제 기본값, 둘 다 없으면 앱 기본값이에요.
 * 요금제 이름과 상품 id는 코드에 쓰지 않고 서버 표에서 읽어요.
 */
class EntitlementSync private constructor(private val context: Context) {
    private val account = AccountRepository.get(context)
    private val repo = EntitlementRepository.get(context)
    private val localProductKey = stringPreferencesKey("local_product")
    /** 무료 공개로 시작한 상품. 로그인하면 계정에도 이어 줘요. */
    private val openProductKey = stringPreferencesKey("open_product")

    @Serializable private data class ProductRow(
        @SerialName("product_id") val productId: String, @SerialName("plan_id") val planId: String,
        val period: String, @SerialName("trial_days") val trialDays: Int = 0,
    )

    @Serializable private data class PlanRow(val id: String)
    @Serializable private data class PriceRow(
        @SerialName("product_id") val productId: String, val price: String,
        @SerialName("per_month") val perMonth: String? = null, @SerialName("price_micros") val priceMicros: Long,
    )

    /** 지금 결제 없이 열어 주는 상품. 무료 공개를 하지 않으면 비어 있어요. [lang]은 AppLanguage 값이에요. */
    suspend fun openOffers(lang: String): List<OpenOffer> {
        val sb = account.client ?: return emptyList()
        val open = openPlans()
        if (open.isEmpty()) return emptyList()
        val prices = sb.from("product_prices").select { filter { eq("store", "google_play"); eq("lang", lang) } }.decodeList<PriceRow>()
        return products().filter { it.planId in open }.mapNotNull { p ->
            prices.firstOrNull { it.productId == p.productId }?.let { OpenOffer(p, it.price, it.perMonth, it.priceMicros) }
        }
    }

    private suspend fun openPlans(): Set<String> {
        val sb = account.client ?: return emptySet()
        return sb.from("plans").select { filter { eq("open_free", true); eq("active", true) } }.decodeList<PlanRow>().map { it.id }.toSet()
    }

    /** 무료 공개로 시작해요. 로그인 전이면 이 휴대폰에만 기억해요. 실패하면 false예요. */
    suspend fun startOpen(productId: String): Boolean = runCatching {
        val e = (if (account.isLoggedIn) startOnAccount(productId) else null) ?: openDefaults(productId) ?: return false
        context.billingStore.edit { it[openProductKey] = productId }
        repo.update(e)
        true
    }.getOrDefault(false)

    /** 로그인은 했지만 가입을 마치지 않았으면 null이에요. */
    private suspend fun startOnAccount(productId: String): Entitlements? = try {
        account.startOpenPlan(productId)
    } catch (e: ApiException) {
        if (e.code == "PROFILE_REQUIRED") null else throw e
    }

    /** 무료 공개 중인 상품의 요금제 기본값. 무료 공개가 끝났으면 null이에요. */
    private suspend fun openDefaults(productId: String): Entitlements? {
        val plan = products().firstOrNull { it.productId == productId }?.planId ?: return null
        return if (plan in openPlans()) planDefaults(plan)?.copy(openFree = true) else null
    }

    private suspend fun planDefaults(plan: String): Entitlements? =
        account.client?.postgrest?.rpc("plan_defaults", buildJsonObject { put("p_plan", plan) })?.decodeAs<Entitlements>()

    /** 탈퇴하며 이 휴대폰의 기록을 지울 때 */
    suspend fun forgetOpen() {
        context.billingStore.edit { it.remove(openProductKey) }
        runCatching { refresh() }
    }

    suspend fun products(): List<PlusProduct> {
        val sb = account.client ?: return emptyList()
        return sb.from("products").select { filter { eq("store", "google_play") } }.decodeList<ProductRow>()
            .map { PlusProduct(it.productId, it.planId, it.period, it.trialDays) }
    }

    /** 로그인 없이 산 구매의 상품 id(기기의 Play 구매 내역) */
    suspend fun setLocalProduct(productId: String?) {
        context.billingStore.edit { if (productId == null) it.remove(localProductKey) else it[localProductKey] = productId }
    }

    suspend fun refresh() {
        val sb = account.client ?: return
        if (account.isLoggedIn) {
            val mine = runCatching { sb.postgrest.rpc("my_entitlements").decodeAs<Entitlements>() }.getOrNull() ?: return
            // 로그인 전에 무료 공개로 시작했으면 계정에도 이어 줘요. 끝났으면 기억한 것을 지워요.
            val open = context.billingStore.data.first()[openProductKey]
            val joined = if (open == null || mine.subscribed) null else try {
                startOnAccount(open)
            } catch (e: ApiException) {
                if (e.code == "OFFER_CLOSED") context.billingStore.edit { it.remove(openProductKey) }
                null
            } catch (_: Exception) {
                null
            }
            repo.update(joined ?: mine)
            return
        }
        val saved = context.billingStore.data.first()
        val product = saved[localProductKey]
        if (product == null) {
            val open = saved[openProductKey] ?: return repo.reset()
            // 연결에 실패하면 쓰던 권한을 그대로 둬요. 무료 공개가 끝난 것이 확실할 때만 기본값으로 돌아가요.
            runCatching { openDefaults(open) }.onSuccess { if (it != null) repo.update(it) else repo.reset() }
            return
        }
        runCatching {
            val plan = products().firstOrNull { it.productId == product }?.planId ?: return
            planDefaults(plan)
        }.onSuccess { it?.let(repo::update) }
    }

    /** billing-verify 응답의 권한으로 바로 바꿔요. */
    fun apply(e: Entitlements) = repo.update(e)

    companion object {
        @Volatile private var instance: EntitlementSync? = null
        fun get(context: Context): EntitlementSync =
            instance ?: synchronized(this) { instance ?: EntitlementSync(context.applicationContext).also { instance = it } }
    }
}
