package app.mumchit.feature.home

import app.mumchit.core.design.MumchitSheet
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.PauseState
import app.mumchit.core.data.Settings
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiSelectCard
import app.mumchit.engine.Reason
import app.mumchit.engine.ReasonPicker
import java.util.Calendar
import java.util.TimeZone

/** 잠시 쉬기 시간. 기능 명세 1장: 15분, 1시간, 오늘 하루 */
object PauseOptions {
    const val MIN_15 = 0
    const val HOUR_1 = 1
    const val TODAY = 2
    /** 이용 기록에 남기는 이름 */
    val keys = listOf("15m", "1h", "today")
    val labels = listOf(R.string.pause_15m, R.string.pause_1h, R.string.pause_today)

    /** 오늘 하루 = 다음 하루 시작 시각까지 */
    fun nextDayStart(nowWall: Long, dayStartMin: Int, zone: TimeZone): Long {
        val c = Calendar.getInstance(zone).apply {
            timeInMillis = nowWall
            set(Calendar.HOUR_OF_DAY, dayStartMin / 60)
            set(Calendar.MINUTE, dayStartMin % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= nowWall) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** StrictPause: 엄격 모드에서 쉬기 전에 따라 쓰는 문장 */
    fun strictSentence(option: Int) = when (option) {
        MIN_15 -> R.string.strict_pause_15m
        HOUR_1 -> R.string.strict_pause_1h
        else -> R.string.strict_pause_today
    }

    fun state(option: Int, nowWall: Long, nowElapsed: Long, dayStartMin: Int, zone: TimeZone): PauseState {
        val until = when (option) {
            MIN_15 -> nowWall + 15 * 60_000L
            HOUR_1 -> nowWall + 60 * 60_000L
            else -> nextDayStart(nowWall, dayStartMin, zone)
        }
        return PauseState(untilWall = until, startedElapsed = nowElapsed, durationMs = until - nowWall)
    }
}

/** 지금 시각으로 쉬기 상태를 만들어요. */
fun pauseNow(option: Int, settings: Settings): PauseState =
    PauseOptions.state(option, System.currentTimeMillis(), SystemClock.elapsedRealtime(), settings.dayStartMin, TimeZone.getTimeZone(settings.zoneId))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PauseSheet(settings: Settings, onDismiss: () -> Unit, onConfirm: (option: Int, reason: Reason?) -> Unit) {
    var reason by remember { mutableStateOf<Reason?>(null) }
    var option by remember { mutableIntStateOf(PauseOptions.HOUR_1) }
    MumchitSheet(
        onDismissRequest = onDismiss,
        footer = {
            UiButton(stringResource(R.string.pause_confirm, stringResource(PauseOptions.labels[option])), { onConfirm(option, reason) })
            UiButton(stringResource(R.string.cancel), onDismiss, variant = ButtonVariant.GHOST, large = false)
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.pause_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.pause_body), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(8)
            PauseOptions.labels.forEachIndexed { i, res ->
                UiSelectCard(stringResource(res), { option = i }, on = option == i, mode = SelectMode.RADIO)
            }
            Gap(8)
            Text(stringResource(R.string.pause_reason), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            ReasonPicker(Reason.SNOOZE, reason, { reason = it }, chips = true)
            if (settings.strictMode) Text(stringResource(R.string.pause_strict_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
        }
    }
}
