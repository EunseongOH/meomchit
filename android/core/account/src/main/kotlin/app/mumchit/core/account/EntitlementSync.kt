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

/** Play 상품 하나(서버 products 표) */
data class PlusProduct(val productId: String, val planId: String, val period: String, val trialDays: Int)

/**
 * 기능 권한을 서버에서 새로 받아요(개발 스펙 8.4, 8.7).
 * 로그인했으면 my_entitlements, 로그인 없이 산 구매가 있으면 그 상품의 요금제 기본값, 둘 다 없으면 앱 기본값이에요.
 * 요금제 이름과 상품 id는 코드에 쓰지 않고 서버 표에서 읽어요.
 */
class EntitlementSync private constructor(private val context: Context) {
    private val account = AccountRepository.get(context)
    private val repo = EntitlementRepository.get(context)
    private val localProductKey = stringPreferencesKey("local_product")

    @Serializable private data class ProductRow(
        @SerialName("product_id") val productId: String, @SerialName("plan_id") val planId: String,
        val period: String, @SerialName("trial_days") val trialDays: Int = 0,
    )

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
            runCatching { sb.postgrest.rpc("my_entitlements").decodeAs<Entitlements>() }.onSuccess(repo::update)
            return
        }
        val product = context.billingStore.data.first()[localProductKey]
        if (product == null) {
            repo.reset()
            return
        }
        runCatching {
            val plan = products().firstOrNull { it.productId == product }?.planId ?: return
            sb.postgrest.rpc("plan_defaults", buildJsonObject { put("p_plan", plan) }).decodeAs<Entitlements>()
        }.onSuccess(repo::update)
    }

    /** billing-verify 응답의 권한으로 바로 바꿔요. */
    fun apply(e: Entitlements) = repo.update(e)

    companion object {
        @Volatile private var instance: EntitlementSync? = null
        fun get(context: Context): EntitlementSync =
            instance ?: synchronized(this) { instance ?: EntitlementSync(context.applicationContext).also { instance = it } }
    }
}
