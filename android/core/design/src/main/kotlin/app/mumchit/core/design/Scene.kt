package app.mumchit.core.design

import androidx.annotation.DrawableRes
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
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

// 같이 줄이기의 하늘 장면. 그림은 docs/brand/scene의 두 장에서 오려 냈어요.

/** 한 사람의 색. 얼굴 뒤의 연한 바탕과 이긴 날 칸에만 써요. 쉼이 몸에는 색을 입히지 않아요. */
data class PlayerTint(val soft: Color, val strong: Color)

/** 나는 늘 하늘색이에요. */
val MyTint = PlayerTint(Color(0xFFCDF2FF), Color(0xFFBDEFFD))

private val OtherTints = listOf(
    PlayerTint(Color(0xFFFFF3D1), Color(0xFFFFE08A)),
    PlayerTint(Color(0xFFDDF6E8), Color(0xFFB4EBCD)),
    PlayerTint(Color(0xFFFFE5EA), Color(0xFFFFC4D0)),
    PlayerTint(Color(0xFFEBE6FF), Color(0xFFD5CBFF)),
    PlayerTint(Color(0xFFFFEBD9), Color(0xFFFFD0A8)),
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
    DAY(Color(0xFF8FD6F4), Color(0xFFEAFAFF)),
    /** 진 결과. 어둡거나 슬프지 않게, 하루가 저문 정도의 색이에요. */
    DUSK(Color(0xFFC9C6F7), Color(0xFFF6F4FF)),
}

/** 상태 표시줄 뒤의 색. 하늘 장면이 화면 맨 위까지 이어져 보이게 MumchitTheme가 칠해요. */
internal val LocalStatusBarColor = staticCompositionLocalOf<MutableState<Color>> { mutableStateOf(MumchitColors.White) }

/** 상태 표시줄 자리의 색. 화면 맨 위 바탕과 같은 색을 주면 끊기지 않고 이어져요. */
@Composable
fun StatusBarColor(color: Color) {
    val bar = LocalStatusBarColor.current
    DisposableEffect(color, bar) {
        bar.value = color
        // 다음 화면이 먼저 색을 바꿨으면 되돌리지 않아요.
        onDispose { if (bar.value == color) bar.value = MumchitColors.White }
    }
}

/** 화면 전체의 하늘 바탕. 아래에 흰 종이([SceneSheet])가 없는 화면은 [fade]로 흰 바탕까지 자연스럽게 이어요. */
@Composable
fun Modifier.sceneSky(sky: SceneSky, fade: Boolean = false): Modifier {
    StatusBarColor(sky.top)
    return drawBehind {
        val end = minOf(520.dp.toPx(), size.height)
        val brush = if (fade) Brush.verticalGradient(0f to sky.top, 0.8f to sky.bottom, 1f to MumchitColors.White, endY = end) else Brush.verticalGradient(listOf(sky.top, sky.bottom), endY = end)
        drawRect(brush, size = Size(size.width, end))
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

/** 뒤에 흐리게 깔리는 구름. 왼쪽 것은 왼쪽 끝에, 오른쪽 것은 오른쪽 끝에 붙여야 잘린 면이 안 보여요. */
enum class BackCloud(@param:DrawableRes internal val res: Int) { LEFT(R.drawable.scene_cloud_left), RIGHT(R.drawable.scene_cloud_right), SMALL(R.drawable.scene_cloud_small) }

@Composable
fun Cloud(cloud: BackCloud, width: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(cloud.res), null, modifier.width(width), contentScale = ContentScale.FillWidth)
}

@Composable
fun CrownIcon(width: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.scene_crown), null, modifier.width(width), contentScale = ContentScale.FillWidth)
}

/** 장면 속 쉼이의 표정. WIN은 왕관을 쓰고 있어요. */
enum class Pose { WIN, HAPPY, CALM }

/** 구름을 탄 쉼이. 높이는 너비의 [CloudShimiRatio]배이고 구름이 아래에 닿아요. [right]는 오른쪽 자리로, 왼쪽을 바라봐요. */
@Composable
fun CloudShimi(pose: Pose, width: Dp, modifier: Modifier = Modifier, right: Boolean = false, faded: Boolean = false) {
    val res = when (pose) {
        Pose.WIN -> if (right) R.drawable.scene_win_r else R.drawable.scene_win_l
        Pose.HAPPY -> if (right) R.drawable.scene_cheer_r else R.drawable.scene_cheer_l
        Pose.CALM -> if (right) R.drawable.scene_calm_r else R.drawable.scene_calm_l
    }
    Box(modifier.size(width, width * CloudShimiRatio).alpha(if (faded) 0.45f else 1f), contentAlignment = Alignment.BottomCenter) {
        Image(painterResource(res), null, Modifier.width(width), contentScale = ContentScale.FillWidth)
    }
}

const val CloudShimiRatio = 1.345f

/** 둥근 바탕 안의 쉼이 얼굴. 사람 목록에 써요. */
@Composable
fun PlayerAvatar(tint: PlayerTint, size: Dp = 44.dp, mood: Mood = Mood.CHEER, crown: Boolean = false, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        Box(Modifier.size(size).clip(CircleShape).background(tint.soft)) {
            Image(painterResource(mood.res), null, Modifier.align(Alignment.TopCenter).offset(y = size * 0.12f).size(size * 1.1f))
        }
        if (crown) CrownIcon(size * 0.46f, Modifier.align(Alignment.TopStart).offset(x = -size * 0.06f, y = -size * 0.16f).graphicsLayer { rotationZ = -18f })
    }
}

/** 시상대 한 칸 위에 선 쉼이의 높이(왕관 포함). 칸 너비의 배수예요. */
const val PodiumShimiRatio = 1.3f

/** 시상대 한 칸과 그 위에 선 쉼이. 칸의 아래는 [SceneSheet]에 가려져요. 전체 높이는 [height] + [width] * [PodiumShimiRatio]예요. */
@Composable
fun PodiumBlock(rank: Int, pose: Pose, width: Dp, height: Dp, modifier: Modifier = Modifier, faded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val figure = when (pose) { Pose.WIN -> R.drawable.scene_stand_win; Pose.HAPPY -> R.drawable.scene_stand_smile; Pose.CALM -> R.drawable.scene_stand_calm }
    Box(modifier.size(width, height + width * PodiumShimiRatio)) {
        val top = width * PodiumShimiRatio
        Image(painterResource(R.drawable.scene_podium), null, Modifier.offset(y = top).size(width, height), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
        // 칸 그림의 그림자가 쉼이 발밑에 오는 자리예요.
        Image(painterResource(figure), null, Modifier.offset(x = width * 0.06f, y = top - width * 1.312f).width(width * 0.898f).alpha(if (faded) 0.45f else 1f), contentScale = ContentScale.FillWidth)
        Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = top + width * 0.24f), horizontalAlignment = Alignment.CenterHorizontally) {
            // 금테와 같은 빛깔로, 돌에 새긴 것처럼 아래에 밝은 선이 비쳐요.
            Text("$rank", fontSize = (width.value * 0.31f).sp, lineHeight = (width.value * 0.35f).sp, fontWeight = FontWeight.Bold,
                style = LocalTextStyle.current.copy(brush = PodiumGold, shadow = Shadow(Color.White.copy(alpha = 0.9f), Offset(0f, 3f), 1f)))
            content()
        }
    }
}

private val PodiumGold = Brush.verticalGradient(listOf(Color(0xFFD2AC5C), Color(0xFFA67F35)))

/** 시상대 위의 글자색. 검정 대신 그림에 맞춘 따뜻한 갈색이에요. */
val PodiumInk = Color(0xFF574D3F)
val PodiumInkSoft = Color(0xFF6E6454)

private class Piece(val x: Float, val y: Float, val w: Float, val h: Float, val angle: Float, val color: Color)

private val ConfettiColors = listOf(Color(0xFFD9B45A), Color(0xFFF2B8CE), Color(0xFF9BD9D0), Color(0xFFFFFFFF), Color(0xFFE6C878))

/** 이겼을 때 한 번 흩날리고 그 자리에 머무는 색종이. 가운데 제목은 가리지 않아요. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    val pieces = remember {
        val r = Random(7)
        List(40) { Piece(r.nextFloat(), r.nextFloat(), 9f + r.nextInt(5), 5f + r.nextInt(3), r.nextFloat() * 180f, ConfettiColors[it % ConfettiColors.size]) }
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
// 살짝 휜 리본 조각. 가운데가 빛을 받아 밝아요.
                val w = p.w.dp.toPx(); val h = p.h.dp.toPx(); val bend = h * 0.45f
                val ribbon = Path().apply {
                    moveTo(at.x - w / 2, at.y - h / 2)
                    quadraticTo(at.x, at.y - h / 2 + bend, at.x + w / 2, at.y - h / 2)
                    lineTo(at.x + w / 2, at.y + h / 2)
                    quadraticTo(at.x, at.y + h / 2 + bend, at.x - w / 2, at.y + h / 2)
                    close()
                }
                drawPath(ribbon, Brush.linearGradient(listOf(p.color, lerp(p.color, Color.White, 0.65f), p.color), Offset(at.x - w / 2, at.y), Offset(at.x + w / 2, at.y)))
            }
        }
    }
}
