package app.mumchit.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Outcomes
import app.mumchit.core.data.TimeLimit
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import app.mumchit.core.design.UiAppIcon
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiSectionDivider
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.durationText
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * AppHistory: 앱별 기록. 볼 수 있는 기간은 Gate(history.days)가 정하고, 그보다 오래된 기록은 지우지 않고 잠가 둬요.
 * 날짜마다 연 횟수와 참은 횟수, 그 아래에 그날의 시도를 시각 순서로 보여줘요.
 */
@Composable
fun AppHistoryScreen(pkg: String, onBack: () -> Unit, onPlus: () -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val runtime = remember { EngineRuntime.get(context) }
    val app by db.restrictedApps().observe(pkg).collectAsState(initial = null)
    val days = remember { EntitlementRepository.get(context).gate().limitOf(Feature.HISTORY_DAYS) }
    val dayKey by runtime.todayKeys.collectAsStateWithLifecycle(runtime.todayKey())
    val today = LocalDate.parse(dayKey)
    val from = days?.let { today.minus(DatePeriod(days = it - 1)).toString() } ?: "0000-01-01"
    val attempts by produceState(emptyList<AttemptEntity>(), pkg, from, dayKey) {
        value = db.attempts().forApp(pkg, from, today.toString()).filter { it.outcome != "PENDING" }.sortedByDescending { it.startedAt }
    }
    val locked by produceState(false, pkg, from) {
        value = days != null && (db.attempts().firstDay(pkg)?.let { it < from } ?: false)
    }
    // 시간을 재기 전의 날은 비워 둬요. 0분으로 보이면 쓰지 않은 날로 읽혀요.
    val usage by remember(pkg, from, dayKey) { db.usage().observeFor(pkg, from, today.toString()) }.collectAsState(initial = emptyList())
    val opened = attempts.count { it.outcome in Outcomes.OPENED }
    val gaveUp = attempts.count { it.outcome == "GAVE_UP" }

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = app?.label ?: "")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                UiAppIcon(pkg, app?.label ?: "", 48)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(app?.label ?: "", fontSize = MumchitType.Title3, fontWeight = FontWeight.Bold)
                    Text(
                        if (days != null) stringResource(R.string.history_range_days, days) else stringResource(R.string.history_range_all),
                        fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary,
                    )
                }
            }
            // 숫자 세 칸은 너비를 같게 나눠서 값이 바뀌어도 칸이 흔들리지 않아요.
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(stringResource(R.string.history_attempts), stringResource(R.string.n_times, attempts.size), Modifier.weight(1f))
                Stat(stringResource(R.string.history_gave_up), stringResource(R.string.n_times, gaveUp), Modifier.weight(1f))
                Stat(stringResource(R.string.history_opened), stringResource(R.string.n_times, opened), Modifier.weight(1f))
            }
            if (usage.isNotEmpty()) {
                Gap(8)
                Stat(stringResource(R.string.history_time), context.durationText(TimeLimit.usedMin(usage.sumOf { it.ms })), Modifier.padding(horizontal = 16.dp).fillMaxWidth())
            }
            if (locked) {
                Gap(12)
                Column(Modifier.padding(horizontal = 16.dp)) {
                    UiCallout(stringResource(R.string.history_locked_title), stringResource(R.string.history_locked_body), brand = true)
                    UiTextLink(stringResource(R.string.history_locked_cta), onPlus)
                }
            }
            UiSectionDivider()
            if (attempts.isEmpty()) {
                Text(stringResource(R.string.history_empty), Modifier.padding(16.dp), fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary)
            }
            attempts.groupBy { it.dayKey }.forEach { (day, list) ->
                val o = list.count { it.outcome in Outcomes.OPENED }
                val g = list.count { it.outcome == "GAVE_UP" }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
                    Text(dayLabel(day), Modifier.weight(1f), fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold)
                    val time = usage.firstOrNull { it.dayKey == day }?.let { context.durationText(TimeLimit.usedMin(it.ms)) }
                    Text(if (time != null) stringResource(R.string.history_day_line_time, time, o, g) else stringResource(R.string.history_day_line, o, g), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
                }
                list.forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(AppLanguage.time(context, a.startedAt), Modifier.width(76.dp), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
                        Text(stringResource(outcomeLabel(a.outcome)), fontSize = MumchitType.Body2,
                            color = if (a.outcome == "GAVE_UP") MumchitColors.SkyText else MumchitColors.Fg,
                            fontWeight = if (a.outcome == "GAVE_UP") FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            Gap(24)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(MumchitColors.Gray50).padding(vertical = 14.dp, horizontal = 12.dp)) {
        Text(label, fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
        Gap(2)
        Text(value, fontSize = MumchitType.Title3, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun dayLabel(key: String): String {
    val d = runCatching { LocalDate.parse(key) }.getOrNull() ?: return key
    return AppLanguage.date(LocalContext.current, "MMMEd", d)
}

private fun outcomeLabel(outcome: String): Int = when (outcome) {
    "GAVE_UP" -> R.string.outcome_gave_up
    "PASSED" -> R.string.outcome_passed
    "FREE_OPEN" -> R.string.outcome_free
    "EMERGENCY" -> R.string.outcome_emergency
    "PAUSED_OPEN" -> R.string.outcome_paused
    "UNLOCKED_OPEN" -> R.string.outcome_unlocked
    "OUTSIDE_WINDOW" -> R.string.outcome_outside
    "LEFT" -> R.string.outcome_left
    else -> R.string.outcome_other
}
