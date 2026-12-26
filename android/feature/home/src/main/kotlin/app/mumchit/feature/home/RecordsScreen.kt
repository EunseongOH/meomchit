package app.mumchit.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
fun RecordsScreen(onApp: (String) -> Unit = {}, together: (@Composable () -> Unit)? = null) {
    // 혼자, 같이 두 갈래. 같이는 계정 모듈이 채워 넣어요(RecordsTogether, RecordsTogetherEmpty).
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        if (together != null) {
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(MumchitColors.Gray100).padding(3.dp)) {
                listOf(R.string.records_solo, R.string.records_together).forEachIndexed { i, label ->
                    val on = tab == i
                    Box(
                        Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (on) MumchitColors.White else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable(role = androidx.compose.ui.semantics.Role.Tab) { tab = i },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(label), fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            color = if (on) MumchitColors.Fg else MumchitColors.FgSecondary)
                    }
                }
            }
        }
        if (tab == 1 && together != null) together() else SoloRecords(onApp)
    }
}

@Composable
private fun SoloRecords(onApp: (String) -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val runtime = remember { EngineRuntime.get(context) }
    val dayKey by runtime.todayKeys.collectAsStateWithLifecycle(runtime.todayKey())
    val today = LocalDate.parse(dayKey)
    val days = remember(today) { (6 downTo 0).map { today.minus(DatePeriod(days = it)) } }
    val attempts by remember(today) { db.attempts().observeRange(days.first().toString(), today.toString()) }.collectAsState(initial = emptyList())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())

    val byDay = attempts.groupBy { it.dayKey }
    val totals = HomeModel.totals(attempts)
    val max = days.maxOf { d -> byDay[d.toString()].orEmpty().count { it.outcome != "PENDING" } }.coerceAtLeast(1)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(R.string.records_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.records_range), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Gap(16)
        Text(stringResource(R.string.records_gave_up, totals.gaveUp), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
        Text(stringResource(R.string.records_of, totals.attempts), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Gap(20)
        // 막대 영역과 요일 줄의 높이를 고정해서 숫자가 생기거나 커져도 요일 줄이 늘 같은 자리에 있어요.
        val barMax = 96.dp
        val today = days.last()
        Row(Modifier.fillMaxWidth()) {
            days.forEach { d ->
                val list = byDay[d.toString()].orEmpty()
                val all = list.count { it.outcome != "PENDING" }
                val gave = list.count { it.outcome == "GAVE_UP" }
                val isToday = d == today
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(barMax + 20.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$all", Modifier.height(16.dp), fontSize = 11.sp, lineHeight = 16.sp,
                                color = if (isToday && all > 0) MumchitColors.Fg else MumchitColors.FgTertiary)
                            Gap(4)
                            Box(Modifier.width(20.dp).height(if (all == 0) 4.dp else barMax * (all.toFloat() / max)).clip(RoundedCornerShape(6.dp)).background(MumchitColors.Gray100)) {
                                Box(Modifier.fillMaxWidth().fillMaxHeight(if (all == 0) 0f else gave.toFloat() / all).align(Alignment.BottomCenter).background(MumchitColors.Sky))
                            }
                        }
                    }
                    Gap(8)
                    Text(stringResource(WEEKDAYS[d.dayOfWeek.ordinal]), Modifier.height(18.dp), fontSize = 12.sp, lineHeight = 18.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) MumchitColors.Fg else MumchitColors.FgSecondary)
                }
            }
        }
        Gap(8)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(3.dp)).background(MumchitColors.Sky))
            Text(" " + stringResource(R.string.legend_gave_up) + "   ", fontSize = 12.sp, color = MumchitColors.FgSecondary)
            Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(3.dp)).background(MumchitColors.Gray100))
            Text(" " + stringResource(R.string.legend_opened), fontSize = 12.sp, color = MumchitColors.FgSecondary)
        }
        Gap(24)
        Text(stringResource(R.string.records_by_app), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        HomeModel.rows(apps, attempts).forEach { r ->
            val all = attempts.count { it.pkg == r.app.pkg && it.outcome != "PENDING" }
            Row(Modifier.fillMaxWidth().clickable { onApp(r.app.pkg) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                UiAppIcon(r.app.pkg, r.app.label)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.app.label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.records_app_line, all, r.gaveUp), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                }
                app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.ChevronRight, MumchitColors.FgTertiary, size = 20.dp)
            }
        }
    }
}

private val WEEKDAYS = listOf(R.string.mon, R.string.tue, R.string.wed, R.string.thu, R.string.fri, R.string.sat, R.string.sun)
