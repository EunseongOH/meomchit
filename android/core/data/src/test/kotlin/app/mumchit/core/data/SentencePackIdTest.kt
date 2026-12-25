package app.mumchit.core.data

import app.mumchit.core.data.SentencePackId.BASIC
import app.mumchit.core.data.SentencePackId.ENGLISH
import org.junit.Assert.assertEquals
import org.junit.Test

class SentencePackIdTest {
    private fun app(p: String, default: Boolean, english: Boolean) =
        RestrictedAppEntity(pkg = p, label = p, addedAt = 0, sourceDefault = default, sourceEnglish = english)

    @Test fun `고른 적이 없으면 영어만 꺼져 있어요`() = assertEquals(SentencePackId.defaults("ko"), SentencePackId.enabled(null, emptyList(), "ko"))

    @Test fun `예전에 앱마다 고른 값을 이어받아요`() {
        assertEquals(SentencePackId.defaults("ko") + ENGLISH, SentencePackId.enabled(null, listOf(app("a", true, false), app("b", false, true)), "ko"))
        assertEquals(emptySet<SentencePackId>(), SentencePackId.enabled(null, listOf(app("a", false, false)), "ko"))
    }

    @Test fun `문장 탭에서 고른 값이 먼저예요`() {
        assertEquals(setOf(BASIC), SentencePackId.enabled(setOf("basic", "없는 모음"), listOf(app("a", true, true)), "ko"))
        assertEquals(emptySet<SentencePackId>(), SentencePackId.enabled(emptySet(), emptyList(), "ko"))
    }

    @Test fun `앱에서 뺀 모음을 적고 읽어요`() {
        val a = app("a", true, false)
        assertEquals(emptySet<SentencePackId>(), a.packsOffSet)
        val b = a.withPacksOff(setOf(ENGLISH, BASIC))
        assertEquals("basic,english", b.packsOff)
        assertEquals(setOf(BASIC, ENGLISH), b.packsOffSet)
        assertEquals(null, b.withPacksOff(emptySet()).packsOff)
    }

    @Test fun `이 앱에 나올 문장이 하나는 남아야 뺄 수 있어요`() {
        val on = setOf(BASIC, ENGLISH)
        assertEquals(setOf(BASIC), SentencePackId.toggledOff(on, emptySet(), BASIC, hasMine = false))
        assertEquals(null, SentencePackId.toggledOff(on, setOf(BASIC), ENGLISH, hasMine = false))
        assertEquals(on, SentencePackId.toggledOff(on, setOf(BASIC), ENGLISH, hasMine = true))
        assertEquals(emptySet<SentencePackId>(), SentencePackId.toggledOff(on, setOf(BASIC), BASIC, hasMine = false))
    }

    @Test fun `언어마다 읽을 수 있는 모음만 켜요`() {
        assertEquals(setOf(BASIC, ENGLISH), SentencePackId.enabled(null, emptyList(), "en"))
        assertEquals(setOf(BASIC, SentencePackId.JAPANESE), SentencePackId.enabled(null, emptyList(), "ja"))
        assertEquals(setOf(BASIC), SentencePackId.enabled(setOf("basic", "korean"), emptyList(), "ja"))
    }

    @Test fun `언어를 바꿔 켜둔 모음이 없어지면 처음 모음을 켜요`() =
        assertEquals(SentencePackId.defaults("en"), SentencePackId.enabled(setOf("korean", "world"), emptyList(), "en"))
}
