package app.mumchit.feature.onboarding

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.mumchit.core.data.DraftApp
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.Event
import app.mumchit.core.data.InstalledApp
import app.mumchit.core.data.InstalledApps
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.OnboardingDraft
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OnboardingViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = SettingsStore(app)
    private val db = MumchitDatabase.get(app)
    private val entitlements = EntitlementRepository.get(app)

    private val _draft = MutableStateFlow<OnboardingDraft?>(null)
    /** null이면 아직 불러오는 중 */
    val draft: StateFlow<OnboardingDraft?> = _draft

    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    val apps: StateFlow<List<InstalledApp>?> = _apps

    init {
        viewModelScope.launch { _draft.value = settings.draft() }
    }

    fun update(change: (OnboardingDraft) -> OnboardingDraft) {
        val next = change(_draft.value ?: OnboardingDraft())
        _draft.value = next
        viewModelScope.launch { settings.saveDraft(next) }
    }

    fun loadApps() {
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.IO) { InstalledApps.list(getApplication()) }
        }
    }

    /** 제한 앱 한도. 숫자는 기능 권한에서 받아요(코드에 쓰지 않아요). */
    fun appLimit(): Int? = entitlements.gate().limitOf(Feature.RESTRICTED_APPS)

    fun canUseTimeLimit(): Boolean = entitlements.gate().check(Feature.TIME_LIMIT) == GateResult.Allowed

    fun toggleApp(app: InstalledApp) = update { d ->
        val selected = d.apps.any { it.pkg == app.pkg }
        d.copy(apps = if (selected) d.apps.filterNot { it.pkg == app.pkg } else d.apps + DraftApp(app.pkg, app.label))
    }

    /** 설정 완료: 고른 앱을 규칙과 함께 저장하고 온보딩을 끝내요. */
    fun finish(invited: Boolean, onDone: () -> Unit) {
        val d = _draft.value ?: return
        viewModelScope.launch {
            val method = when {
                d.typing && d.meditation -> RestrictedAppEntity.METHOD_BOTH
                d.meditation -> RestrictedAppEntity.METHOD_MEDITATION
                else -> RestrictedAppEntity.METHOD_TYPING
            }
            d.apps.forEach { a ->
                db.restrictedApps().upsert(
                    RestrictedAppEntity(pkg = a.pkg, label = a.label, rule = d.rule, freeN = d.freeN, timeMin = d.timeMin, method = method, escalate = d.escalate),
                )
            }
            settings.finishOnboarding()
            Track.log(Event.ONBOARDING_DONE, "goals" to d.goals.sorted().joinToString(",").ifEmpty { "none" }, "apps" to d.apps.size, "rule" to d.rule,
                "free_n" to d.freeN, "typing" to d.typing, "meditation" to d.meditation, "escalate" to d.escalate, "invited" to invited)
            onDone()
        }
    }
}

/** 앱 선택 화면의 상태 계산. 한도에 닿으면 고르지 않은 앱은 막아요. */
object AppSelection {
    fun canSelectMore(selectedCount: Int, limit: Int?): Boolean = limit == null || selectedCount < limit
    fun isDisabled(isSelected: Boolean, selectedCount: Int, limit: Int?): Boolean =
        !isSelected && !canSelectMore(selectedCount, limit)
}
