package app.mumchit.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType

/** 시도, 참음, 열림 세 칸. 홈, 기록, 앱별 기록이 같은 순서로 보여줘요. */
@Composable
internal fun CountTrio(t: HomeModel.Totals, background: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(background).padding(vertical = 14.dp)) {
        Count(stringResource(R.string.stat_attempts), t.attempts, MumchitColors.Fg, Modifier.weight(1f))
        Count(stringResource(R.string.stat_gave_up), t.gaveUp, MumchitColors.SkyText, Modifier.weight(1f))
        Count(stringResource(R.string.stat_opened), t.opened, MumchitColors.Fg, Modifier.weight(1f))
    }
}

@Composable
private fun Count(label: String, n: Int, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = MumchitType.Caption1, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
        Text(stringResource(R.string.times, n), fontSize = MumchitType.Title2, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

/** 앱별 기록에서 세 칸 아래에 보여주는 사용 시간 */
@Composable
internal fun TimeUsed(value: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.Gray50).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.history_time), Modifier.weight(1f), fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary)
        Text(value, fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold, color = MumchitColors.Fg, maxLines = 1)
    }
}

/** 앱 줄 오른쪽의 "열림 25번". 어느 화면에서나 열림만 보여줘요. */
@Composable
internal fun OpenedCount(n: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.stat_opened), Modifier.alignByBaseline(), fontSize = MumchitType.Caption2, color = MumchitColors.FgTertiary, maxLines = 1)
        Text(stringResource(R.string.times, n), Modifier.alignByBaseline(), fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold, color = MumchitColors.Fg, maxLines = 1)
    }
}

/** 제목과 그 오른쪽의 기간. 크기와 색으로 위계를 나눠요. */
@Composable
internal fun TitleWithRange(title: String, range: String, titleSize: TextUnit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.alignByBaseline().weight(1f, fill = false), fontSize = titleSize, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(range, Modifier.alignByBaseline(), fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary, maxLines = 1)
    }
}
