package app.mumchit.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.AttemptEntity
import app.mumchit.core.data.SnoozeEntity
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import app.mumchit.engine.reasonText
import kotlinx.datetime.LocalDate

/** 시도 아래에 붙는 작은 줄. 얼마나 쓰기로(쉬기로) 했는지와 이유예요. */
@Composable
internal fun AttemptDetail(a: AttemptEntity, snooze: SnoozeEntity?) {
    a.passMinutes?.let { DetailLine(stringResource(R.string.history_use_minutes, it)) }
    snooze?.let { DetailLine(snoozeTitle(it)) }
    (reasonText(a.emergencyReason, a.reasonNote) ?: snooze?.let { reasonText(it.reason, it.reasonNote) })
        ?.let { DetailLine(stringResource(R.string.history_reason, it)) }
}

/** 기록 탭의 잠시 쉬기 한 줄 */
@Composable
internal fun SnoozeRow(s: SnoozeEntity) {
    val context = LocalContext.current
    val day = AppLanguage.date(context, "MMMEd", LocalDate.parse(s.dayKey))
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(snoozeTitle(s), fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold)
        DetailLine(stringResource(R.string.snooze_when, day, AppLanguage.time(context, s.startedAt), AppLanguage.time(context, s.until)))
        reasonText(s.reason, s.reasonNote)?.let { DetailLine(stringResource(R.string.history_reason, it)) }
        s.endedAt?.let { DetailLine(stringResource(R.string.snooze_ended_early, AppLanguage.time(context, it))) }
    }
}

@Composable
private fun snoozeTitle(s: SnoozeEntity): String {
    val i = PauseOptions.keys.indexOf(s.option)
    return if (i < 0) stringResource(R.string.pause) else stringResource(R.string.snooze_chosen, stringResource(PauseOptions.labels[i]))
}

@Composable
private fun DetailLine(text: String) = Text(text, fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
