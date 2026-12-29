package app.mumchit.core.model.entitlement

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 서버 my_entitlements()의 응답. 개발 스펙 8.7.
 * 요금제 이름(plan)은 화면 표시용이에요. 기능을 쓸 수 있는지는 features로만 판단해요.
 */
@Serializable
data class Entitlements(
    val plan: String,
    @SerialName("config_version") val configVersion: Int,
    @SerialName("valid_until") val validUntil: String? = null,
    /** 구독이 아니라 무료 공개로 쓰는 중이에요. */
    @SerialName("open_free") val openFree: Boolean = false,
    val features: Map<String, FeatureGrant>,
) {
    /** 유료 요금제를 쓰는 중인지(구독이나 무료 공개). 설정에서 안내와 관리 중 무엇을 열지 고를 때만 써요. */
    val subscribed: Boolean get() = validUntil != null || openFree
}

@Serializable
data class FeatureGrant(
    val enabled: Boolean = true,
    /** null이면 한도 없음 */
    val limit: Int? = null,
    val overflow: String = "none",
)

/**
 * 앱 코드가 아는 기능 키. 새 기능은 유료 계획이 없어도 여기에 키를 만들어 Gate로 물어봐요.
 * 서버 설정에 없는 키는 막지 않아요(열린 채로 출시하고 나중에 서버에서만 바꿀 수 있게).
 */
enum class Feature(val key: String) {
    RESTRICTED_APPS("restricted_apps.max"),
    SENTENCES("sentences.max"),
    HISTORY_DAYS("history.days"),
    GROUP_CHALLENGE_CREATE("group_challenge.create"),
    CHALLENGE_CONCURRENT("challenge.concurrent.max"),
    PREMIUM_SENTENCE_PACKS("sentence_packs.premium"),
    ENGLISH_SENTENCES("sentence_packs.english"),
    TIME_WINDOWS("time_windows.max"),
    REASON_NOTE("reasons.note"),
    TIME_LIMIT("time_limit"),
}
