package app.mumchit.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class Settings(
    /** 하루 시작 시간(분). 기본 오전 4시 */
    val dayStartMin: Int = 240,
    val onboardingDone: Boolean = false,
    /** 동의한 베타 테스트 참여 약관의 버전 */
    val betaAgreed: String? = null,
    /** 급한 일 바로 열기 하루 횟수. 0이면 쓰지 않기 */
    val emergencyPerDay: Int = 2,
    val pause: PauseState? = null,
    /** 엄격 모드: 규칙을 풀거나 쉬거나 앱을 뺄 때 문장을 따라 써요 */
    val strictMode: Boolean = false,
    /** 시작을 기다리거나 진행 중인 도전에 건 내 앱. 서버에서 받아 두고 엔진이 오프라인에서도 써요. */
    val challengeApps: Set<String> = emptySet(),
    /** 허락받은 해제: 앱 → 끝나는 시각(서버 시각, ms) */
    val unlockGrants: Map<String, Long> = emptyMap(),
    /** 켜둔 문장 모음. 문장 탭에서 아직 고르지 않았으면 null이에요(SentencePackId.enabled로 읽어요). */
    val sentencePacks: Set<String>? = null,
) {
    /** 휴대폰의 지금 시간대. 여행하면 바뀌니까 담아 두지 않고 쓸 때마다 읽어요. */
    val zoneId: String get() = java.util.TimeZone.getDefault().id
}

/**
 * 잠시 쉬기. 벽시계와 부팅 후 경과 시간을 함께 저장해서, 시계를 바꿔도 늘어나지 않게 해요(개발 스펙 4.4).
 * 재부팅하면 경과 시간이 0부터라 끝난 것으로 봐요.
 */
@Serializable
data class PauseState(
    val untilWall: Long,
    val startedElapsed: Long,
    val durationMs: Long,
) {
    fun isActive(wallMs: Long, elapsedMs: Long): Boolean =
        wallMs < untilWall && elapsedMs >= startedElapsed && elapsedMs - startedElapsed < durationMs

    /** 설정 저장용 글자. 직렬화 라이브러리를 거치지 않아 설정 읽기가 늘 가벼워요. */
    fun encode(): String = "v1|$untilWall|$startedElapsed|$durationMs"

    companion object {
        /** 예전 JSON 형식이나 깨진 값은 쉬기가 없는 것으로 봐요. */
        fun decode(s: String): PauseState? {
            val p = s.split('|')
            if (p.size != 4 || p[0] != "v1") return null
            return PauseState(p[1].toLongOrNull() ?: return null, p[2].toLongOrNull() ?: return null, p[3].toLongOrNull() ?: return null)
        }
    }
}

/**
 * 온보딩 중에 고른 값. 앱을 닫았다 열어도 이어서 하도록 저장해요(기능 명세 3.3).
 * route는 docs/screens.md의 화면 이름이에요.
 */
@Serializable
data class OnboardingDraft(
    val route: String = "Splash",
    val goals: Set<String> = emptySet(),
    val apps: List<DraftApp> = emptyList(),
    val rule: String = RestrictedAppEntity.RULE_N_FREE,
    val freeN: Int = 3,
    val typing: Boolean = true,
    val meditation: Boolean = false,
    val escalate: Boolean = true,
)

@Serializable
data class DraftApp(val pkg: String, val label: String)

/**
 * 도전 중에 친구가 보낸 응원. 멈칫 화면의 문장으로 써요(기능 명세 4.2, 6.3).
 * 서버에서 받아 기기에 두고, 엔진은 네트워크 없이 이것만 읽어요.
 */
@Serializable
data class CheerCache(val id: String, val fromId: String, val fromName: String, val text: String)

@Serializable
private data class CheerList(val items: List<CheerCache> = emptyList())

private val Context.dataStore by preferencesDataStore(name = "settings")
private val json = Json { ignoreUnknownKeys = true }

/** 베타 테스트 참여 약관(web/beta) 버전. 본문을 바꾸면 올려요. 그러면 다시 동의를 받아요. */
const val BETA_TERMS_VERSION = "2026-12-27"

class SettingsStore(private val context: Context) {
    private val dayStartKey = intPreferencesKey("day_start_min")
    private val onboardingDoneKey = booleanPreferencesKey("onboarding_done")
    private val betaAgreedKey = stringPreferencesKey("beta_agreed")
    private val draftKey = stringPreferencesKey("onboarding_draft")
    private val emergencyKey = intPreferencesKey("emergency_per_day")
    private val pauseKey = stringPreferencesKey("pause")
    private val strictKey = booleanPreferencesKey("strict_mode")
    private val challengeAppsKey = stringSetPreferencesKey("challenge_apps")
    private val grantsKey = stringSetPreferencesKey("unlock_grants")
    private val sentencePacksKey = stringSetPreferencesKey("sentence_packs")
    private val cheersKey = stringPreferencesKey("cheers")
    private val hiddenCheersKey = stringSetPreferencesKey("hidden_cheers")
    private val pendingReportsKey = stringSetPreferencesKey("pending_cheer_reports")

    /** 숨기지 않은 응원만. 숨긴 응원은 다시 나오지 않아요. */
    val cheers: Flow<List<CheerCache>> = context.dataStore.data.map { p ->
        val hidden = p[hiddenCheersKey].orEmpty()
        val list = p[cheersKey]?.let { runCatching { json.decodeFromString(CheerList.serializer(), it).items }.getOrNull() }.orEmpty()
        list.filter { it.id !in hidden }
    }

    suspend fun setCheers(list: List<CheerCache>) {
        context.dataStore.edit { it[cheersKey] = json.encodeToString(CheerList.serializer(), CheerList(list)) }
    }

    suspend fun hideCheer(id: String) {
        context.dataStore.edit { it[hiddenCheersKey] = it[hiddenCheersKey].orEmpty() + id }
    }

    /** 멈칫 화면에서 누른 신고. 엔진은 서버를 부르지 않아서, 계정 모듈이 다음 동기화 때 보내요. */
    suspend fun queueCheerReport(cheerId: String, fromId: String) {
        context.dataStore.edit {
            it[pendingReportsKey] = it[pendingReportsKey].orEmpty() + "$cheerId|$fromId"
            it[hiddenCheersKey] = it[hiddenCheersKey].orEmpty() + cheerId
        }
    }

    /** 보낼 신고를 꺼내요. 보낸 뒤 doneReports로 지워요. */
    suspend fun pendingCheerReports(): Set<String> = context.dataStore.data.first()[pendingReportsKey].orEmpty()

    suspend fun doneCheerReports(sent: Set<String>) {
        context.dataStore.edit { it[pendingReportsKey] = it[pendingReportsKey].orEmpty() - sent }
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            dayStartMin = p[dayStartKey] ?: Settings().dayStartMin,
            onboardingDone = p[onboardingDoneKey] ?: false,
            betaAgreed = p[betaAgreedKey],
            emergencyPerDay = p[emergencyKey] ?: Settings().emergencyPerDay,
            strictMode = p[strictKey] ?: false,
            challengeApps = p[challengeAppsKey] ?: emptySet(),
            unlockGrants = p[grantsKey].orEmpty().mapNotNull { e ->
                val i = e.lastIndexOf('|')
                if (i <= 0) null else e.substring(0, i) to (e.substring(i + 1).toLongOrNull() ?: return@mapNotNull null)
            }.toMap(),
            pause = p[pauseKey]?.let(PauseState::decode),
            sentencePacks = p[sentencePacksKey],
        )
    }

    suspend fun agreeBeta() {
        context.dataStore.edit { it[betaAgreedKey] = BETA_TERMS_VERSION }
    }

    suspend fun setDayStart(minutes: Int) {
        context.dataStore.edit { it[dayStartKey] = minutes }
    }

    suspend fun setEmergencyPerDay(n: Int) {
        context.dataStore.edit { it[emergencyKey] = n }
    }

    suspend fun setUnlockGrants(grants: Map<String, Long>) {
        context.dataStore.edit { it[grantsKey] = grants.map { (k, v) -> "$k|$v" }.toSet() }
    }

    suspend fun setChallengeApps(pkgs: Set<String>) {
        context.dataStore.edit { it[challengeAppsKey] = pkgs }
    }

    suspend fun setSentencePacks(keys: Set<String>?) {
        context.dataStore.edit { if (keys == null) it.remove(sentencePacksKey) else it[sentencePacksKey] = keys }
    }

    suspend fun setStrictMode(on: Boolean) {
        context.dataStore.edit { it[strictKey] = on }
    }

    suspend fun setPause(pause: PauseState?) {
        context.dataStore.edit {
            if (pause == null) it.remove(pauseKey) else it[pauseKey] = pause.encode()
        }
    }

    /** 탈퇴하며 이 기기의 기록도 지울 때. 다음 실행은 온보딩부터예요. */
    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }

    suspend fun draft(): OnboardingDraft =
        context.dataStore.data.first()[draftKey]?.let { runCatching { json.decodeFromString(OnboardingDraft.serializer(), it) }.getOrNull() }
            ?: OnboardingDraft()

    suspend fun saveDraft(draft: OnboardingDraft) {
        context.dataStore.edit { it[draftKey] = json.encodeToString(OnboardingDraft.serializer(), draft) }
    }

    suspend fun finishOnboarding() {
        context.dataStore.edit {
            it[onboardingDoneKey] = true
            it.remove(draftKey)
        }
    }
}
