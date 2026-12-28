package app.mumchit.feature.apps

import android.text.format.DateFormat
import app.mumchit.core.design.MumchitSheet
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.Event
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.TimeWindowEntity
import app.mumchit.core.data.Track
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiSectionLabel
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.TimeWindow
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import app.mumchit.engine.TypeToConfirm
import kotlinx.coroutines.launch

/** 엄격 모드에서 느슨하게 바꾸기 전에 확인할 동작 */
private sealed interface Pending {
    data object ToWindows : Pending
    data class Remove(val id: Long) : Pending
    data class Edit(val w: TimeWindowEntity) : Pending
}

/** TimeWindows: 앱 상세의 적용 시간대. 바꾸면 바로 저장돼요. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeWindowsScreen(pkg: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val store = remember { SettingsStore(context) }
    val gate = remember { EntitlementRepository.get(context).gate() }
    val scope = rememberCoroutineScope()
    val settings by store.settings.collectAsState(initial = Settings())
    val app by db.restrictedApps().observe(pkg).collectAsState(initial = null)
    val windows by db.timeWindows().observeFor(pkg).collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<TimeWindowEntity?>(null) }
    var menuFor by remember { mutableStateOf<TimeWindowEntity?>(null) }
    var pending by remember { mutableStateOf<Pending?>(null) }
    val a = app ?: return
    val windowsMode = a.windowMode == RestrictedAppEntity.WINDOW_WINDOWS

    fun apply(p: Pending) {
        scope.launch {
            when (p) {
                Pending.ToWindows -> db.restrictedApps().upsert(a.copy(windowMode = RestrictedAppEntity.WINDOW_WINDOWS))
                is Pending.Remove -> db.timeWindows().delete(p.id)
                is Pending.Edit -> db.timeWindows().upsert(p.w)
            }
            Track.log(Event.WINDOW_CHANGE, "what" to when (p) {
                Pending.ToWindows -> "windows"
                is Pending.Remove -> "remove"
                is Pending.Edit -> if (p.w.id == 0L) "add" else "edit"
            }, "count" to windows.size)
        }
    }
    /** 시간대를 줄이거나 하루 종일에서 바꾸는 건 느슨해지는 쪽이라 엄격 모드면 문장을 따라 써요. */
    fun request(p: Pending, looser: Boolean) {
        if (settings.strictMode && looser) pending = p else apply(p)
    }

    pending?.let { p ->
        TypeToConfirm(
            title = stringResource(R.string.strict_loosen_title),
            body = stringResource(R.string.strict_loosen_body),
            target = stringResource(R.string.strict_loosen_sentence, a.label),
            confirmLabel = stringResource(R.string.save),
            onBack = { pending = null },
            onConfirm = { apply(p); pending = null },
        )
        return
    }

    val limitHit = gate.check(Feature.TIME_WINDOWS, windows.size) as? GateResult.AtLimit
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.opt_windows))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiSectionLabel(stringResource(R.string.windows_apply))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UiSelectCard(stringResource(R.string.windows_always), {
                    if (windowsMode) Track.log(Event.WINDOW_CHANGE, "what" to "always", "count" to windows.size)
                    scope.launch { db.restrictedApps().upsert(a.copy(windowMode = RestrictedAppEntity.WINDOW_ALWAYS)) }
                }, detail = stringResource(R.string.windows_always_detail), on = !windowsMode)
                UiSelectCard(stringResource(R.string.windows_only), { if (!windowsMode) request(Pending.ToWindows, looser = true) },
                    detail = stringResource(R.string.windows_only_detail), on = windowsMode)
            }
            if (windowsMode) {
                Gap(20)
                UiSectionLabel(stringResource(R.string.windows_list))
                Text(stringResource(R.string.windows_merge), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp))
                windows.forEach { w ->
                    val m = w.toModel()
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(WindowText.title(context, m), fontSize = 16.sp)
                            Text(WindowText.detail(context, m), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                        }
                        IconButton(onClick = { menuFor = w }) { Text("⋯", fontSize = 20.sp, color = MumchitColors.FgSecondary) }
                    }
                }
                if (windows.isEmpty()) {
                    Text(stringResource(R.string.windows_empty), fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(16.dp))
                }
                Gap(8)
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (limitHit != null) {
                        UiCallout(null, stringResource(R.string.windows_limit, limitHit.limit))
                    } else {
                        UiButton(stringResource(R.string.windows_add), {
                            editing = TimeWindowEntity(pkg = pkg, days = TimeWindow.WEEKDAYS, startMin = 22 * 60, endMin = 7 * 60)
                        }, variant = ButtonVariant.WEAK)
                    }
                }
            }
            Gap(16)
            Text(stringResource(R.string.windows_challenge_note), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp))
            Gap(24)
        }
    }

    editing?.let { w ->
        WindowSheet(w, onDismiss = { editing = null }) { saved ->
            editing = null
            // 새로 더하는 건 엄해지는 쪽이고, 고치는 건 느슨해질 수 있어요.
            request(Pending.Edit(saved), looser = saved.id != 0L)
        }
    }
    menuFor?.let { w ->
        MumchitSheet(onDismissRequest = { menuFor = null }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(WindowText.title(context, w.toModel()), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
                Text(stringResource(R.string.edit), fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { menuFor = null; editing = w }.padding(16.dp))
                Text(stringResource(R.string.delete), fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable {
                    menuFor = null; request(Pending.Remove(w.id), looser = true)
                }.padding(16.dp))
            }
        }
    }
}

/** TimeWindowAdd: 요일과 시작, 끝 시각 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WindowSheet(initial: TimeWindowEntity, onDismiss: () -> Unit, onSave: (TimeWindowEntity) -> Unit) {
    val context = LocalContext.current
    var days by remember { mutableIntStateOf(initial.days) }
    var start by remember { mutableIntStateOf(initial.startMin) }
    var end by remember { mutableIntStateOf(initial.endMin) }
    val names = stringArrayResource(R.array.day_names)
    fun pick(current: Int, set: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> set(h * 60 + m) }, current / 60, current % 60, DateFormat.is24HourFormat(context)).show()
    }
    MumchitSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(stringResource(if (initial.id == 0L) R.string.windows_add else R.string.windows_edit), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Gap(16)
            Text(stringResource(R.string.windows_days), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.FgSecondary)
            Gap(8)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                names.forEachIndexed { i, n ->
                    val bit = 1 shl i
                    val on = days and bit != 0
                    TextButton(onClick = { days = days xor bit }, modifier = Modifier.weight(1f)) {
                        Text(n, color = if (on) MumchitColors.SkyText else MumchitColors.FgTertiary, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            Gap(16)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    UiSelectCard(WindowText.time(context, start), { pick(start) { start = it } }, detail = stringResource(R.string.windows_start), mode = SelectMode.NONE)
                }
                Column(Modifier.weight(1f)) {
                    UiSelectCard(WindowText.time(context, end), { pick(end) { end = it } }, detail = stringResource(R.string.windows_end), mode = SelectMode.NONE)
                }
            }
            Gap(8)
            val w = TimeWindow(days, start, end)
            Text(
                when {
                    w.allDay -> stringResource(R.string.windows_all_day_note)
                    w.overnight -> stringResource(R.string.windows_next_day, WindowText.time(context, end))
                    else -> ""
                },
                fontSize = 13.sp, color = MumchitColors.FgTertiary,
            )
            Gap(16)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(0.4f)) { UiButton(stringResource(R.string.cancel), onDismiss, variant = ButtonVariant.WEAK) }
                Column(Modifier.weight(0.6f)) {
                    UiButton(stringResource(if (initial.id == 0L) R.string.windows_add_confirm else R.string.save),
                        { onSave(initial.copy(days = days, startMin = start, endMin = end)) }, enabled = days != 0)
                }
            }
        }
    }
}
