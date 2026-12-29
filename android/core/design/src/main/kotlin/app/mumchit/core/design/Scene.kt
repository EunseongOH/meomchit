package app.mumchit.core.design

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

// 같이 줄이기의 하늘 장면. 구름, 시상대, 왕관, 선물은 쉼이와 같은 질감의 그림이에요.

/** 한 사람의 색. 쉼이 몸, 얼굴 뒤의 연한 바탕, 이긴 날 칸에 같이 써요. */
data class PlayerTint(val body: Color, val soft: Color, val strong: Color)

/** 나는 늘 하얀 쉼이예요. */
val MyTint = PlayerTint(Color.White, Color(0xFFCDF2FF), Color(0xFFBDEFFD))

private val OtherTints = listOf(
    PlayerTint(Color(0xFFFFE296), Color(0xFFFFF3D1), Color(0xFFFFE08A)),
    PlayerTint(Color(0xFFB8ECD0), Color(0xFFDDF6E8), Color(0xFFB4EBCD)),
    PlayerTint(Color(0xFFFFC8D4), Color(0xFFFFE5EA), Color(0xFFFFC4D0)),
    PlayerTint(Color(0xFFD6CCFF), Color(0xFFEBE6FF), Color(0xFFD5CBFF)),
    PlayerTint(Color(0xFFFFD4B0), Color(0xFFFFEBD9), Color(0xFFFFD0A8)),
)

/** 사람마다 정해진 색. 어느 화면에서나 같은 사람은 같은 색이고, 한 도전 안에서는 겹치지 않아요. */
fun playerTints(ids: List<String>, myId: String): Map<String, PlayerTint> {
    val used = mutableSetOf<Int>()
    return ids.distinct().sorted().associateWith { id ->
        if (id == myId) return@associateWith MyTint
        var i = id.hashCode().mod(OtherTints.size)
        if (used.size < OtherTints.size) while (i in used) i = (i + 1) % OtherTints.size
        used += i
        OtherTints[i]
    }
}

fun playerTint(id: String): PlayerTint = playerTints(listOf(id), "").getValue(id)

enum class SceneSky(val top: Color, val bottom: Color) {
    DAY(Color(0xFF8FDDF9), Color(0xFFEAFAFF)),
    /** 진 결과. 어둡거나 슬프지 않게, 하루가 저문 정도의 색이에요. */
    DUSK(Color(0xFFC9C6F7), Color(0xFFF6F4FF)),
}

/** 상태 표시줄 뒤의 색. 하늘 장면이 화면 맨 위까지 이어져 보이게 MumchitTheme가 칠해요. */
internal val LocalStatusBarColor = staticCompositionLocalOf<MutableState<Color>> { mutableStateOf(MumchitColors.White) }

/** 화면 전체의 하늘 바탕. 아래쪽은 흰색이라 흰 종이([SceneSheet])와 이어져요. */
@Composable
fun Modifier.sceneSky(sky: SceneSky): Modifier {
    val bar = LocalStatusBarColor.current
    DisposableEffect(sky, bar) {
        bar.value = sky.top
        // 다음 화면이 먼저 색을 바꿨으면 되돌리지 않아요.
        onDispose { if (bar.value == sky.top) bar.value = MumchitColors.White }
    }
    return drawBehind {
        val end = minOf(520.dp.toPx(), size.height)
        drawRect(Brush.verticalGradient(listOf(sky.top, sky.bottom), endY = end), size = Size(size.width, end))
    }
}

/** 하늘 아래에서 올라온 흰 종이. 자세한 내용을 담아요. */
@Composable
fun SceneSheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(MumchitColors.White).padding(top = 20.dp), content = content)
}

/** 하늘 위의 짧은 안내 */
@Composable
fun ScenePill(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.clip(CircleShape).background(MumchitColors.White.copy(alpha = 0.8f)).padding(horizontal = 12.dp, vertical = 5.dp),
        fontSize = MumchitType.Caption1, fontWeight = FontWeight.SemiBold, color = MumchitColors.SkyCardText)
}

/** 처음 보일 때 0에서 1로. 휴대폰에서 애니메이션을 꺼 두면 바로 1이에요. */
@Composable
fun rememberEntrance(): State<Float> {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    return animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 180f), label = "entrance")
}

/** 구름 위에서 천천히 오르내려요. [phase]를 다르게 주면 서로 엇갈려요. */
@Composable
fun Modifier.floating(phase: Int = 0): Modifier {
    val move = rememberInfiniteTransition(label = "float")
        .animateFloat(-1f, 1f, infiniteRepeatable(tween(2200 + phase * 300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
    return graphicsLayer { translationY = move.value * 4.dp.toPx() }
}

@Composable
fun Cloud(width: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.scene_cloud), null, modifier.width(width), contentScale = ContentScale.FillWidth)
}

@Composable
fun GiftBox(width: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.scene_gift), null, modifier.width(width), contentScale = ContentScale.FillWidth)
}

@Composable
fun CrownIcon(width: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.scene_crown), null, modifier.width(width), contentScale = ContentScale.FillWidth)
}

/** 색을 입힌 쉼이. 높이는 너비의 1.27배(왕관 자리 포함)이고, 꼬리 끝이 아래에 닿아요. */
@Composable
fun PlayerShimi(mood: Mood, tint: PlayerTint, width: Dp, modifier: Modifier = Modifier, crown: Boolean = false, faded: Boolean = false) {
    Box(modifier.size(width, width * 1.27f).alpha(if (faded) 0.45f else 1f)) {
        Image(painterResource(mood.res), null, Modifier.align(Alignment.BottomCenter).offset(y = width * 0.03f).size(width),
            colorFilter = if (tint.body == Color.White) null else ColorFilter.tint(tint.body, BlendMode.Modulate))
        if (crown) CrownIcon(width * 0.42f, Modifier.offset(x = width * 0.21f, y = width * 0.03f).graphicsLayer { rotationZ = -8f })
    }
}

/** 둥근 바탕 안의 쉼이 얼굴. 사람 목록에 써요. */
@Composable
fun PlayerAvatar(tint: PlayerTint, size: Dp = 44.dp, mood: Mood = Mood.CHEER, crown: Boolean = false, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        Box(Modifier.size(size).clip(CircleShape).background(tint.soft)) {
            Image(painterResource(mood.res), null, Modifier.align(Alignment.TopCenter).offset(y = size * 0.12f).size(size * 1.1f),
                colorFilter = if (tint.body == Color.White) null else ColorFilter.tint(tint.body, BlendMode.Modulate))
        }
        if (crown) CrownIcon(size * 0.46f, Modifier.align(Alignment.TopStart).offset(x = -size * 0.06f, y = -size * 0.16f).graphicsLayer { rotationZ = -18f })
    }
}

private val PodiumColors = listOf(Color(0xFFFFD65C), Color(0xFF9EE5FB), Color(0xFFFFC3CC))

/** 시상대 한 칸. 아래는 [SceneSheet]에 가려져요. */
@Composable
fun PodiumBlock(rank: Int, width: Dp, height: Dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.size(width, height)) {
        Image(painterResource(R.drawable.scene_podium), null, Modifier.size(width, height), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop,
            colorFilter = ColorFilter.tint(PodiumColors[(rank - 1).coerceIn(0, 2)], BlendMode.Modulate))
        Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = width * 0.23f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$rank", fontSize = (width.value * 0.27f).sp, lineHeight = (width.value * 0.31f).sp, fontWeight = FontWeight.Bold, color = MumchitColors.White)
            content()
        }
    }
}

private class Piece(val x: Float, val y: Float, val w: Float, val h: Float, val angle: Float, val color: Color)

private val ConfettiColors = listOf(Color(0xFF4FD6F8), Color(0xFFFFD65C), Color(0xFFFFA9B8), Color(0xFF9BE3BC), Color(0xFFB9A9FF), Color.White)

/** 이겼을 때 한 번 흩날리고 그 자리에 머무는 색종이. 가운데 제목은 가리지 않아요. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    val pieces = remember {
        val r = Random(7)
        List(64) { Piece(r.nextFloat(), r.nextFloat(), 6f + r.nextInt(5), 6f + r.nextInt(7), r.nextFloat() * 180f, ConfettiColors[it % ConfettiColors.size]) }
            .filterNot { it.y < 0.24f && it.x in 0.16f..0.84f }
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val fall by animateFloatAsState(if (shown) 1f else 0f, tween(1800, easing = LinearOutSlowInEasing), label = "confetti")
    Canvas(modifier) {
        pieces.forEach { p ->
            val at = Offset(p.x * size.width, (p.y - (1f - fall) * 1.1f) * size.height)
            if (at.y < 0f) return@forEach
            rotate(p.angle + (1f - fall) * 540f, at) {
                drawRoundRect(p.color, Offset(at.x - p.w.dp.toPx() / 2, at.y - p.h.dp.toPx() / 2), Size(p.w.dp.toPx(), p.h.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
        }
    }
}
