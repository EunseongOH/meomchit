package app.mumchit.core.model.entitlement

sealed interface GateResult {
    data object Allowed : GateResult
    /** 한도에 닿아서 하나 더는 안 돼요. limit은 안내 문구에 넣어요. */
    data class AtLimit(val feature: Feature, val limit: Int) : GateResult
    /** 이 요금제에서 꺼진 기능이에요. */
    data class Locked(val feature: Feature) : GateResult
}

/**
 * 화면과 엔진은 요금제 이름이나 숫자(3, 5, 28)를 직접 쓰지 않고 Gate에 물어봐요.
 */
class Gate(private val entitlements: Entitlements) {

    /** current = 지금 쓰고 있는 수. 하나 더 추가할 수 있는지 물을 때 써요. */
    fun check(feature: Feature, current: Int? = null): GateResult {
        val grant = entitlements.features[feature.key] ?: return GateResult.Allowed
        if (!grant.enabled) return GateResult.Locked(feature)
        val limit = grant.limit
        if (current != null && limit != null && current >= limit) {
            return GateResult.AtLimit(feature, limit)
        }
        return GateResult.Allowed
    }

    /** 한도. null이면 없음. 꺼진 기능은 0으로 봐요. */
    fun limitOf(feature: Feature): Int? {
        val grant = entitlements.features[feature.key] ?: return null
        return if (grant.enabled) grant.limit else 0
    }

    /** 한도가 줄어서 지금 쓰는 수가 넘쳤는지. 넘치면 overflow 정책을 실행해요. */
    fun overflowOf(feature: Feature, inUse: Int): Int {
        val limit = limitOf(feature) ?: return 0
        return (inUse - limit).coerceAtLeast(0)
    }
}
