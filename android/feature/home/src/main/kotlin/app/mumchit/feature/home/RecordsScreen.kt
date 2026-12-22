package app.mumchit.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiAppIcon
import app.mumchit.core.design.UiAppInitial
import app.mumchit.engine.EngineRuntime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** 기록. 최근 7일(오늘 포함)의 요일별 시도와 앱별 합계예요. 지난 기록 한도는 이후 Gate(history.days)로 정해요. */
@Composable
fun RecordsScreen() {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val runtime = remember { EngineRuntime.get(context) }
    val today = LocalDate.parse(runtime.todayKey())
    val days = remember(today) { (6 downTo 0).map { today.minus(DatePeriod(days = it)) } }
    val attempts by remember(today) { db.attempts().observeRange(days.first().toString(), today.toString()) }.collectAsState(initial = emptyList())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())

    val byDay = attempts.groupBy { it.dayKey }
    val totals = HomeModel.totals(attempts)
    val max = days.maxOf { d -> byDay[d.toString()].orEmpty().count { it.outcome != "PENDING" } }.coerceAtLeast(1)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(R.string.records_title), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.records_range), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Gap(16)
        Text(stringResource(R.string.records_gave_up, totals.gaveUp), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
        Text(stringResource(R.string.records_of, totals.attempts), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Gap(20)
        Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            days.forEach { d ->
                val list = byDay[d.toString()].orEmpty()
                val all = list.count { it.outcome != "PENDING" }
                val gave = list.count { it.outcome == "GAVE_UP" }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$all", fontSize = 11.sp, color = MumchitColors.FgTertiary)
                    Box(Modifier.width(18.dp).height((100f * all / max).dp.coerceAtLeast(2.dp)).clip(RoundedCornerShape(6.dp)).background(MumchitColors.Line)) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(if (all == 0) 0f else gave.toFloat() / all).align(Alignment.BottomCenter).background(MumchitColors.Sky))
                    }
                    Text(stringResource(WEEKDAYS[d.dayOfWeek.ordinal]), fontSize = 12.sp, color = MumchitColors.FgSecondary)
                }
            }
        }
        Gap(8)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(10.dp).height(10.dp).background(MumchitColors.Sky))
            Text(" " + stringResource(R.string.legend_gave_up) + "   ", fontSize = 12.sp, color = MumchitColors.FgSecondary)
            Box(Modifier.width(10.dp).height(10.dp).background(MumchitColors.Line))
            Text(" " + stringResource(R.string.legend_opened), fontSize = 12.sp, color = MumchitColors.FgSecondary)
        }
        Gap(24)
        Text(stringResource(R.string.records_by_app), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        HomeModel.rows(apps, attempts).forEach { r ->
            val all = attempts.count { it.pkg == r.app.pkg && it.outcome != "PENDING" }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                UiAppIcon(r.app.pkg, r.app.label)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.app.label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.records_app_line, all, r.gaveUp), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                }
            }
        }
    }
}

private val WEEKDAYS = listOf(R.string.mon, R.string.tue, R.string.wed, R.string.thu, R.string.fri, R.string.sat, R.string.sun)
