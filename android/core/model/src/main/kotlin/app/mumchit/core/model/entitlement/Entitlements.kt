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
    val features: Map<String, FeatureGrant>,
)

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
