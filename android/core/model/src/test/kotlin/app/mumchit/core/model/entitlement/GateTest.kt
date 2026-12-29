package app.mumchit.core.model.entitlement

import org.junit.Assert.assertEquals
import org.junit.Test

class GateTest {
    private fun ent(vararg f: Pair<Feature, FeatureGrant>) =
        Entitlements(plan = "free", configVersion = 1, features = f.associate { it.first.key to it.second })

    @Test fun `한도에 닿으면 AtLimit`() {
        val gate = Gate(ent(Feature.RESTRICTED_APPS to FeatureGrant(limit = 3)))
        assertEquals(GateResult.Allowed, gate.check(Feature.RESTRICTED_APPS, current = 2))
        assertEquals(GateResult.AtLimit(Feature.RESTRICTED_APPS, 3), gate.check(Feature.RESTRICTED_APPS, current = 3))
    }

    @Test fun `구독이나 무료 공개로 쓰면 관리 화면을 열어요`() {
        assertEquals(false, ent().subscribed)
        assertEquals(true, ent().copy(openFree = true).subscribed)
        assertEquals(true, ent().copy(validUntil = "2027-01-01T00:00:00Z").subscribed)
    }

    @Test fun `꺼진 기능은 Locked`() {
        val gate = Gate(ent(Feature.GROUP_CHALLENGE_CREATE to FeatureGrant(enabled = false)))
        assertEquals(GateResult.Locked(Feature.GROUP_CHALLENGE_CREATE), gate.check(Feature.GROUP_CHALLENGE_CREATE))
    }

    @Test fun `설정에 없는 기능은 열려 있어요`() {
        assertEquals(GateResult.Allowed, Gate(ent()).check(Feature.TIME_WINDOWS, current = 100))
    }

    @Test fun `한도가 줄면 넘친 수를 알려줘요`() {
        val gate = Gate(ent(Feature.SENTENCES to FeatureGrant(limit = 5)))
        assertEquals(3, gate.overflowOf(Feature.SENTENCES, inUse = 8))
        assertEquals(0, gate.overflowOf(Feature.SENTENCES, inUse = 4))
    }
}
