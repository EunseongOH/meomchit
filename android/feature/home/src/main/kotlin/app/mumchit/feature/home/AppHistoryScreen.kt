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
import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Outcomes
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    val today = LocalDate.parse(runtime.todayKey())
    val from = days?.let { today.minus(DatePeriod(days = it - 1)).toString() } ?: "0000-01-01"
    val attempts by produceState(emptyList<AttemptEntity>(), pkg, from) {
        value = db.attempts().forApp(pkg, from, today.toString()).filter { it.outcome != "PENDING" }.sortedByDescending { it.startedAt }
    }
    val locked by produceState(false, pkg, from) {
        value = days != null && (db.attempts().firstDay(pkg)?.let { it < from } ?: false)
    }
    val opened = attempts.count { it.outcome in Outcomes.OPENED }
    val gaveUp = attempts.count { it.outcome == "GAVE_UP" }
    val time = SimpleDateFormat("a h:mm", Locale.KOREAN)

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
                    Text(stringResource(R.string.history_day_line, o, g), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
                }
                list.forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(time.format(Date(a.startedAt)), Modifier.width(76.dp), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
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
    val names = listOf(R.string.mon, R.string.tue, R.string.wed, R.string.thu, R.string.fri, R.string.sat, R.string.sun)
    return stringResource(R.string.history_day_label, d.month.ordinal + 1, d.day, stringResource(names[d.dayOfWeek.ordinal]))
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
