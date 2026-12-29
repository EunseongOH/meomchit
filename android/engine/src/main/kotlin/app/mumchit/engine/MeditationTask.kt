package app.mumchit.engine

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import kotlinx.coroutines.delay

/** 들이쉬는 시간과 내쉬는 시간(초). 한 번 숨 쉬는 데 이 시간의 두 배가 걸려요. */
private const val BREATH = 4

private val halo = Brush.radialGradient(0f to Color.White, 0.5f to Color.White, 0.86f to Color(0xFFBCEEFE), 1f to Color(0x00BCEEFE))

/** Wait: 명상. 숨에 맞춰 빛이 커졌다 작아지고, 둥근 고리가 지난 시간만큼 차요. */
@Composable
internal fun MeditationTask(seconds: Int, onGiveUp: () -> Unit, onDone: () -> Unit) {
    var left by remember { mutableIntStateOf(seconds) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        started = true
        while (left > 0) {
            delay(1_000)
            left -= 1
        }
    }
    val done = left == 0
    val passed = seconds - left
    val breatheIn = passed / BREATH % 2 == 0
    // 휴대폰에서 움직임을 꺼 두었으면 커진 모습 그대로 멈춰 있어요.
    val resolver = LocalContext.current.contentResolver
    val still = remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val breath by animateFloatAsState(if (still || done || (started && breatheIn)) 1f else 0f, tween(BREATH * 1_000, easing = EaseInOutSine), label = "breath")
    val progress by animateFloatAsState(if (seconds > 0) passed / seconds.toFloat() else 1f, tween(1_000, easing = LinearEasing), label = "progress")

    Text(if (seconds % 60 == 0) stringResource(R.string.meditation_label_min, seconds / 60) else stringResource(R.string.meditation_label),
        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
    Gap(6)
    Text(stringResource(R.string.meditation_guide), fontSize = 16.sp, lineHeight = 24.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
    Gap(20)
    Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(248.dp).graphicsLayer {
            scaleX = 0.64f + 0.42f * breath
            scaleY = scaleX
            alpha = 0.6f + 0.4f * breath
        }) { drawCircle(halo) }
        Canvas(Modifier.fillMaxSize()) {
            val line = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
            val edge = 6.dp.toPx()
            val area = Size(size.width - edge * 2, size.height - edge * 2)
            drawArc(Color.White, 0f, 360f, false, Offset(edge, edge), area, style = line)
            if (progress > 0f) drawArc(MumchitColors.Sky, -90f, 360f * progress, false, Offset(edge, edge), area, style = line)
        }
        Mascot(Mood.BREATHE, 190, Modifier.graphicsLayer {
            scaleX = 0.84f + 0.16f * breath
            scaleY = scaleX
            translationY = 4.dp.toPx() * (1f - breath)
        })
    }
    Gap(16)
    Text(stringResource(if (done) R.string.meditation_finished else if (breatheIn) R.string.breathe_in else R.string.breathe_out),
        fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MumchitColors.Fg, textAlign = TextAlign.Center)
    Gap(6)
    Text(stringResource(R.string.meditation_left, "%d:%02d".format(left / 60, left % 60)), fontSize = 15.sp, color = MumchitColors.FgSecondary)
    Gap(28)
    UiButton(stringResource(R.string.give_up), onGiveUp, variant = ButtonVariant.BRAND)
    Gap(8)
    UiButton(stringResource(if (done) R.string.meditation_done else R.string.meditation_wait), onDone, enabled = done)
}
