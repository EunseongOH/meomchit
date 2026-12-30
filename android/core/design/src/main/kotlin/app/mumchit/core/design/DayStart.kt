package app.mumchit.core.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 하루 시작 시간(분) 고르기. 설정과 도전 만들기가 같은 값과 문구를 써요. */
object DayStart {
    /** 자정부터 오전 3시까지 한 시간 간격. 그 밖은 직접 정하기에서 30분 단위로 */
    val presets = listOf(0, 60, 120, 180)
    const val STEP = 30
    const val MAX = 6 * 60
}

@Composable
fun dayStartText(min: Int): String = when {
    min == 0 -> stringResource(R.string.midnight)
    min % 60 == 0 -> stringResource(R.string.am_hour, min / 60)
    min < 60 -> stringResource(R.string.midnight_half)
    else -> stringResource(R.string.am_hour_half, min / 60)
}

/** 직접 정하기: 30분씩 당기거나 늦춰요. */
@Composable
fun UiDayStartStepper(min: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) = UiStepper(
    value = dayStartText(min),
    onMinus = { onChange(min - DayStart.STEP) },
    onPlus = { onChange(min + DayStart.STEP) },
    minusEnabled = min > 0,
    plusEnabled = min < DayStart.MAX,
    minusLabel = stringResource(R.string.step_earlier),
    plusLabel = stringResource(R.string.step_later),
    modifier = modifier,
)
