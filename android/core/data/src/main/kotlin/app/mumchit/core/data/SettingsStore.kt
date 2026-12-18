package app.mumchit.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class Settings(
    /** 하루 시작 시간(분). 기본 오전 4시 */
    val dayStartMin: Int = 240,
    val zoneId: String = java.util.TimeZone.getDefault().id,
    val onboardingDone: Boolean = false,
)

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

private val Context.dataStore by preferencesDataStore(name = "settings")
private val json = Json { ignoreUnknownKeys = true }

class SettingsStore(private val context: Context) {
    private val dayStartKey = intPreferencesKey("day_start_min")
    private val onboardingDoneKey = booleanPreferencesKey("onboarding_done")
    private val draftKey = stringPreferencesKey("onboarding_draft")

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            dayStartMin = p[dayStartKey] ?: Settings().dayStartMin,
            onboardingDone = p[onboardingDoneKey] ?: false,
        )
    }

    suspend fun setDayStart(minutes: Int) {
        context.dataStore.edit { it[dayStartKey] = minutes }
    }

    suspend fun draft(): OnboardingDraft =
        context.dataStore.data.first()[draftKey]?.let { runCatching { json.decodeFromString<OnboardingDraft>(it) }.getOrNull() }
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
