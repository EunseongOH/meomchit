package app.mumchit.feature.apps

import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.Event
import app.mumchit.core.design.MumchitSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.InstalledApps
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.RuleDiff
import app.mumchit.core.data.SentencePackId
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.TimeLimit
import app.mumchit.core.data.Track
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiAppIcon
import app.mumchit.core.design.UiAppInitial
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiOptionSheet
import app.mumchit.core.design.UiSectionLabel
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiStepper
import app.mumchit.core.design.UiSwitchRow
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.TypeToConfirm
import app.mumchit.engine.durationText
import app.mumchit.engine.nameRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 옵션 시트에서 고르는 값. 기능 명세 1장의 선택지예요. */
internal object AppOptions {
    val meditationSec = listOf(30, 60, 180)
    /** null = 매번 물어보기 */
    val passMinutes = listOf<Int?>(null, 5, 15, 30)
    val reentrySec = listOf(0, 60, 300)
    /** 하루에 그냥 열 횟수 범위 */
    const val FREE_MIN = 1
    const val FREE_MAX = 10
}

private enum class Sheet { SENTENCES, MEDITATION, PASS, REENTRY }

/** AppRule: 앱 상세의 규칙. 바꾼 값은 저장을 눌러야 적용돼요. */
@Composable
fun AppRuleScreen(pkg: String, onBack: () -> Unit, onWindows: () -> Unit, onRemove: () -> Unit, onUnlockRequest: () -> Unit = {}) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val runtime = remember { EngineRuntime.get(context) }
    val store = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    val settings by store.settings.collectAsState(initial = Settings())
    var original by remember { mutableStateOf<RestrictedAppEntity?>(null) }
    var draft by remember { mutableStateOf<RestrictedAppEntity?>(null) }
    LaunchedEffect(pkg) {
        val a = db.restrictedApps().observe(pkg).first()
        original = a
        draft = a
    }
    val saved by db.restrictedApps().observe(pkg).collectAsState(initial = null)
    val windows by db.timeWindows().observeFor(pkg).collectAsState(initial = emptyList())
    val dayKey by runtime.todayKeys.collectAsStateWithLifecycle(runtime.todayKey())
    val attempts by remember(dayKey) { db.attempts().observeDay(dayKey) }.collectAsState(initial = emptyList())
    val usedMs by remember(dayKey) { db.usage().observeFor(pkg, dayKey, dayKey).map { l -> l.sumOf { it.ms } } }.collectAsState(initial = 0L)
    val avgMin by produceState<Int?>(null, pkg) { value = withContext(Dispatchers.IO) { InstalledApps.dailyAvgMinutes(context, pkg) } }
    val canUseTime = remember { EntitlementRepository.get(context).gate().check(Feature.TIME_LIMIT) == GateResult.Allowed }
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val mine by db.sentences().observeAll().collectAsState(initial = emptyList())
    val packs = SentencePackId.enabled(settings.sentencePacks, apps, AppLanguage.of(context))
    val hasMine = mine.any { it.enabled && it.appliesTo(pkg) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var confirmLoosen by remember { mutableStateOf(false) }
    var lockedNotice by remember { mutableStateOf(false) }

    val d = draft ?: return Box(Modifier.fillMaxSize())
    // 시간대 화면에서 바꾼 값은 바로 저장되니 draft에도 반영해요.
    val windowMode = saved?.windowMode ?: d.windowMode
    val label = d.label

    fun save() {
        val toSave = d.copy(windowMode = windowMode)
        scope.launch {
            db.restrictedApps().upsert(toSave)
            Track.log(Event.RULE_CHANGE, "rule" to toSave.rule, "free_n" to toSave.freeN, "method" to toSave.method, "meditation_sec" to toSave.meditationSec,
                "pass_min" to toSave.passMinutes, "reentry_sec" to toSave.reentrySec, "escalate" to toSave.escalate, "notify" to toSave.notifyFree,
                "packs_off" to toSave.packsOffSet.size, "looser" to (saved?.let { RuleDiff.isLooser(it, toSave) } ?: false))
            onBack()
        }
    }

    if (confirmLoosen) {
        TypeToConfirm(
            title = stringResource(R.string.strict_loosen_title),
            body = stringResource(R.string.strict_loosen_body),
            target = stringResource(R.string.strict_loosen_sentence, label),
            confirmLabel = stringResource(R.string.save),
            onBack = { confirmLoosen = false },
            onConfirm = ::save,
        )
        return
    }

    val todayAttempts = attempts.filter { it.pkg == pkg && it.outcome in app.mumchit.core.data.Outcomes.COUNTED }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = label)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                UiAppIcon(pkg, label, sizeDp = 48)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    val gaveUp = todayAttempts.count { it.outcome in app.mumchit.core.data.Outcomes.GAVE_UP }
                    Text(if (saved?.rule == RestrictedAppEntity.RULE_TIME) stringResource(R.string.rule_today_time, context.durationText(TimeLimit.usedMin(usedMs)), gaveUp)
                        else stringResource(R.string.rule_today, todayAttempts.size, gaveUp),
                        fontSize = 14.sp, color = MumchitColors.FgSecondary)
                }
            }
            // AppRuleChallenge: 도전 중인 앱은 더 엄하게만 바로 바꿀 수 있어요(기능 명세 5장).
            val inChallenge = pkg in settings.challengeApps
            if (inChallenge) {
                Gap(12)
                Box(Modifier.padding(horizontal = 16.dp)) { UiCallout(stringResource(R.string.challenge_lock_title), stringResource(R.string.challenge_lock_body), brand = true) }
            }
            Gap(20)
            UiSectionLabel(stringResource(R.string.rule_when))
            Column(Modifier.padding(horizontal = 16.dp)) {
                UiSelectCard(stringResource(R.string.rule_every), { draft = d.copy(rule = RestrictedAppEntity.RULE_EVERY) },
                    detail = stringResource(R.string.rule_every_detail), on = d.rule == RestrictedAppEntity.RULE_EVERY)
                Gap(8)
                UiSelectCard(stringResource(R.string.rule_free), { draft = d.copy(rule = RestrictedAppEntity.RULE_N_FREE) },
                    detail = stringResource(R.string.rule_free_detail), on = d.rule == RestrictedAppEntity.RULE_N_FREE)
                if (canUseTime || d.rule == RestrictedAppEntity.RULE_TIME) {
                    Gap(8)
                    UiSelectCard(stringResource(R.string.rule_time), { draft = d.copy(rule = RestrictedAppEntity.RULE_TIME) },
                        detail = stringResource(R.string.rule_time_detail), on = d.rule == RestrictedAppEntity.RULE_TIME)
                }
            }
            if (d.rule == RestrictedAppEntity.RULE_TIME) {
                Gap(8)
                Column(Modifier.padding(horizontal = 16.dp)) {
                    UiStepper(stringResource(R.string.rule_time_n), d.timeMin, { draft = d.copy(timeMin = it) }, TimeLimit.MIN_MIN, TimeLimit.MAX_MIN,
                        step = TimeLimit.STEP_MIN, text = context.durationText(d.timeMin))
                    avgMin?.let {
                        Gap(8)
                        Text(usageText(it), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                    }
                }
                UiSwitchRow(stringResource(R.string.rule_notify_time), stringResource(R.string.rule_notify_time_detail), d.notifyFree) { draft = d.copy(notifyFree = it) }
            }
            if (d.rule == RestrictedAppEntity.RULE_N_FREE) {
                Gap(8)
                Box(Modifier.padding(horizontal = 16.dp)) {
                    UiStepper(stringResource(R.string.rule_free_n), d.freeN, { draft = d.copy(freeN = it) }, AppOptions.FREE_MIN, AppOptions.FREE_MAX)
                }
                UiSwitchRow(stringResource(R.string.rule_notify), stringResource(R.string.rule_notify_detail), d.notifyFree) { draft = d.copy(notifyFree = it) }
            }
            Divider()
            UiSectionLabel(stringResource(R.string.rule_method_title))
            Text(stringResource(R.string.rule_method_detail), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp))
            Gap(8)
            val typing = d.method != RestrictedAppEntity.METHOD_MEDITATION
            val meditation = d.method != RestrictedAppEntity.METHOD_TYPING
            fun method(t: Boolean, m: Boolean) = when {
                t && m -> RestrictedAppEntity.METHOD_BOTH
                m -> RestrictedAppEntity.METHOD_MEDITATION
                else -> RestrictedAppEntity.METHOD_TYPING
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                // 둘 중 하나는 꼭 켜져 있어요.
                UiSelectCard(stringResource(R.string.method_typing), { if (meditation || !typing) draft = d.copy(method = method(!typing, meditation)) },
                    on = typing, mode = SelectMode.CHECK)
                Gap(8)
                UiSelectCard(stringResource(R.string.rule_method_meditation), { if (typing || !meditation) draft = d.copy(method = method(typing, !meditation)) },
                    on = meditation, mode = SelectMode.CHECK)
            }
            Gap(8)
            if (typing) UiListRow(stringResource(R.string.opt_source), detail = sentencesText(hasMine, packs - d.packsOffSet), onClick = { sheet = Sheet.SENTENCES })
            if (meditation) UiListRow(stringResource(R.string.opt_meditation), value = meditationText(d.meditationSec), onClick = { sheet = Sheet.MEDITATION })
            UiListRow(stringResource(R.string.opt_pass), value = passText(d.passMinutes), onClick = { sheet = Sheet.PASS })
            UiSwitchRow(stringResource(R.string.opt_escalate), stringResource(R.string.opt_escalate_detail), d.escalate) { draft = d.copy(escalate = it) }
            UiListRow(stringResource(R.string.opt_reentry), stringResource(R.string.opt_reentry_detail), value = reentryText(d.reentrySec), onClick = { sheet = Sheet.REENTRY })
            UiListRow(
                stringResource(R.string.opt_windows),
                value = if (windowMode == RestrictedAppEntity.WINDOW_WINDOWS && windows.isNotEmpty())
                    stringResource(R.string.windows_count, windows.size) else stringResource(R.string.windows_always),
                onClick = onWindows,
            )
            Divider()
            if (pkg in settings.challengeApps) {
                UiListRow(stringResource(R.string.unlock_request_row), stringResource(R.string.unlock_request_detail), onClick = onUnlockRequest)
            } else {
                UiListRow(stringResource(R.string.remove_title), stringResource(R.string.remove_detail), onClick = onRemove)
            }
            if (lockedNotice) Text(stringResource(R.string.challenge_looser_blocked), fontSize = 13.sp, color = MumchitColors.CriticalText, modifier = Modifier.padding(16.dp))
            Gap(16)
        }
        Box(Modifier.padding(16.dp)) {
            UiButton(stringResource(R.string.save), {
                val o = original
                val looser = o != null && RuleDiff.isLooser(o, d.copy(windowMode = windowMode))
                when {
                    looser && pkg in settings.challengeApps -> lockedNotice = true
                    looser && settings.strictMode -> confirmLoosen = true
                    else -> save()
                }
            })
        }
    }

    when (sheet) {
        Sheet.SENTENCES -> SentencesSheet(packs, d.packsOffSet, hasMine, onDismiss = { sheet = null }) { draft = d.withPacksOff(it); sheet = null }
        Sheet.MEDITATION -> UiOptionSheet(
            stringResource(R.string.opt_meditation), stringResource(R.string.opt_meditation_desc),
            AppOptions.meditationSec.map { meditationText(it) }, selected = AppOptions.meditationSec.indexOf(d.meditationSec),
            saveLabel = stringResource(R.string.save), onDismiss = { sheet = null },
        ) { draft = d.copy(meditationSec = AppOptions.meditationSec[it]); sheet = null }
        Sheet.PASS -> UiOptionSheet(
            stringResource(R.string.opt_pass), stringResource(R.string.opt_pass_desc),
            AppOptions.passMinutes.map { passText(it) }, details = listOf(stringResource(R.string.opt_pass_ask_detail)),
            selected = AppOptions.passMinutes.indexOf(d.passMinutes),
            saveLabel = stringResource(R.string.save), onDismiss = { sheet = null },
        ) { draft = d.copy(passMinutes = AppOptions.passMinutes[it]); sheet = null }
        Sheet.REENTRY -> UiOptionSheet(
            stringResource(R.string.opt_reentry), stringResource(R.string.opt_reentry_desc),
            AppOptions.reentrySec.map { reentryText(it) },
            details = listOf(stringResource(R.string.reentry_0_detail), stringResource(R.string.reentry_n_detail), stringResource(R.string.reentry_n_detail)),
            selected = AppOptions.reentrySec.indexOf(d.reentrySec),
            saveLabel = stringResource(R.string.save), onDismiss = { sheet = null },
        ) { draft = d.copy(reentrySec = AppOptions.reentrySec[it]); sheet = null }
        null -> Unit
    }
}

@Composable
private fun Divider() {
    Gap(8)
    Box(Modifier.fillMaxWidth().height(8.dp).background(MumchitColors.Gray50))
    Gap(16)
}

/** OptSentences: 문장 탭에서 켜둔 모음 중 이 앱에서만 뺄 것을 골라요. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SentencesSheet(packs: Set<SentencePackId>, saved: Set<SentencePackId>, hasMine: Boolean, onDismiss: () -> Unit, onSave: (Set<SentencePackId>) -> Unit) {
    var off by remember { mutableStateOf(saved) }
    var keepOne by remember { mutableStateOf(false) }
    MumchitSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.opt_source), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Gap(6)
                Text(stringResource(if (packs.isEmpty()) R.string.opt_source_none else R.string.opt_source_desc), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            }
            Gap(8)
            SentencePackId.entries.filter { it in packs }.forEach { id ->
                UiSwitchRow(stringResource(id.nameRes), on = id !in off) {
                    val next = SentencePackId.toggledOff(packs, off, id, hasMine)
                    keepOne = next == null
                    if (next != null) off = next
                }
            }
            if (keepOne) Text(stringResource(R.string.opt_source_keep_one), fontSize = 13.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Gap(16)
            Box(Modifier.padding(horizontal = 16.dp)) { UiButton(stringResource(R.string.save), { onSave(off) }) }
        }
    }
}

/** 이 앱에서 나오는 문장. 내 문장은 이 앱에 고른 것이 있을 때만 적어요. */
@Composable
private fun sentencesText(hasMine: Boolean, packs: Set<SentencePackId>): String {
    val names = buildList {
        if (hasMine) add(stringResource(R.string.source_mine))
        SentencePackId.entries.filter { it in packs }.forEach { add(stringResource(it.nameRes)) }
    }
    return AppLanguage.join(LocalContext.current, names.ifEmpty { listOf(stringResource(SentencePackId.BASIC.nameRes)) })
}

@Composable
internal fun meditationText(sec: Int): String =
    if (sec < 60) stringResource(R.string.seconds, sec) else stringResource(R.string.minutes, sec / 60)

@Composable
internal fun passText(min: Int?): String = if (min == null) stringResource(R.string.pass_ask) else stringResource(R.string.minutes, min)

@Composable
internal fun reentryText(sec: Int): String = when (sec) {
    0 -> stringResource(R.string.reentry_0)
    else -> stringResource(R.string.reentry_n, sec / 60)
}
