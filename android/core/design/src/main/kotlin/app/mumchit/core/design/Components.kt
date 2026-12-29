package app.mumchit.core.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 캔버스의 Ui* 컴포넌트를 Compose로 옮긴 것. 이름을 캔버스와 같게 둬요.

enum class ButtonVariant { NEUTRAL, BRAND, WEAK, GHOST, CRITICAL }

/**
 * 버튼. 상태마다 색이 달라요(디자인 시스템 Button 상태).
 * 기본: 진한 바탕 흰 글자 / 누름: 한 단계 더 진하게 / 비활성: 연회색 바탕 회색 글자 / 진행 중: 글자 대신 작은 로딩.
 * 되돌릴 수 없는 동작(CRITICAL)도 빨간 바탕 대신 붉은 기 도는 흰 바탕에 붉은 글자로 조용하게 보여요.
 *
 * 높이: 바탕이 있는 긴 버튼은 모두 기본 높이(52)로 두고, 중요도는 색으로만 나눠요.
 * large = false(40)는 바탕이 없는 GHOST와, 사람 이름 옆처럼 줄 안에 들어가는 작은 버튼에만 써요.
 */
@Composable
fun UiButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.NEUTRAL,
    enabled: Boolean = true,
    large: Boolean = true,
    loading: Boolean = false,
) {
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val (bg, pressedBg, fg) = when (variant) {
        ButtonVariant.NEUTRAL -> Triple(MumchitColors.NeutralCta, MumchitColors.NeutralCtaPressed, MumchitColors.White)
        ButtonVariant.BRAND -> Triple(MumchitColors.Sky, MumchitColors.SkyPressed, MumchitColors.Fg)
        ButtonVariant.WEAK -> Triple(MumchitColors.Gray100, MumchitColors.WeakPressed, MumchitColors.Fg)
        ButtonVariant.GHOST -> Triple(Color.Transparent, MumchitColors.Gray100, MumchitColors.FgSecondary)
        ButtonVariant.CRITICAL -> Triple(MumchitColors.CriticalWeakBg, MumchitColors.CriticalWeakPressed, MumchitColors.CriticalWeakFg)
    }
    val active = enabled && !loading
    Button(
        onClick = onClick,
        enabled = active,
        interactionSource = source,
        modifier = modifier.fillMaxWidth().height(if (large) 52.dp else 40.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (pressed) pressedBg else bg, contentColor = fg,
            // 진행 중일 때는 기본 색을 유지하고 로딩만 보여요. 조건이 안 맞아 못 누를 때만 회색이에요.
            disabledContainerColor = if (loading) bg else if (variant == ButtonVariant.GHOST) Color.Transparent else MumchitColors.DisabledBg,
            disabledContentColor = if (loading) fg else MumchitColors.DisabledFg,
        ),
        elevation = null,
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.dp)
        } else {
            Text(label, fontSize = if (large) 16.sp else 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun UiTextLink(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Text(label, fontSize = 14.sp, color = MumchitColors.FgSecondary)
    }
}

/** 위 막대. step은 "2/5" 같은 진행 표시, action은 오른쪽 글자 버튼(건너뛰기 등). */
@Composable
fun UiTopNav(
    onBack: (() -> Unit)? = null,
    title: String = "",
    step: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { UiIcon(MIcon.ArrowLeft, MumchitColors.Fg) }
        } else Spacer(Modifier.width(12.dp)) // 막대의 4dp와 더해 본문과 같은 16dp 선에 맞춰요.
        Text(title, Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp), fontSize = MumchitType.Title3, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (step != null) Text(step, fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(end = 16.dp))
        if (action != null) TextButton(onClick = onAction) { Text(action, color = MumchitColors.FgSecondary, fontSize = 14.sp) }
    }
}

@Composable
fun UiPageHeading(title: String, sub: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = MumchitColors.Fg)
        if (sub != null) {
            Spacer(Modifier.height(8.dp))
            Text(sub, fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary)
        }
    }
}

@Composable
fun UiSectionLabel(text: String, modifier: Modifier = Modifier) {
    // 목록 줄과 같은 16dp 안쪽 여백에 맞춰서 제목과 줄의 왼쪽 끝이 같은 선에 있어요.
    Text(text, modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold, color = MumchitColors.FgTertiary)
}

/** 순서대로 하는 안내의 번호. 숫자 폭이 모두 같아서 줄마다 글이 같은 선에서 시작해요. */
@Composable
fun UiStepNumber(number: Int) {
    Text("$number", Modifier.padding(end = 12.dp), fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
}

enum class SelectMode { RADIO, CHECK, NONE }

/** 선택 카드. 선택되면 하늘색 배경, 진한 테두리는 쓰지 않아요. */
@Composable
fun UiSelectCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    meta: String? = null,
    on: Boolean = false,
    mode: SelectMode = SelectMode.RADIO,
    disabled: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    val bg = if (on) MumchitColors.SelectedBg else MumchitColors.White
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg)
            .border(BorderStroke(1.dp, if (on) MumchitColors.Sky.copy(alpha = 0.4f) else MumchitColors.Line), RoundedCornerShape(12.dp))
            .clickable(enabled = !disabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold, color = if (disabled) MumchitColors.FgTertiary else MumchitColors.Fg,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, Modifier.padding(top = 2.dp), fontSize = MumchitType.Caption1, color = MumchitColors.FgTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (meta != null) Text(meta, fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(start = 8.dp))
        if (mode != SelectMode.NONE) { Spacer(Modifier.width(12.dp)); UiCheckbox(on = on, round = mode == SelectMode.RADIO, disabled = disabled) }
    }
}

@Composable
fun UiCheckbox(on: Boolean, round: Boolean = false, disabled: Boolean = false) {
    val shape = if (round) CircleShape else RoundedCornerShape(6.dp)
    Box(
        Modifier.size(22.dp).clip(shape)
            .background(if (on) MumchitColors.Control else Color.Transparent)
            .border(2.dp, if (on) MumchitColors.Control else MumchitColors.Disabled, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) UiIcon(MIcon.Check, MumchitColors.White, size = 14.dp)
    }
    if (disabled) Unit
}

@Composable
fun UiStepper(
    label: String, value: Int, onChange: (Int) -> Unit, min: Int, max: Int, modifier: Modifier = Modifier,
    step: Int = 1,
    /** 숫자 대신 보여줄 글("1시간 30분"). 값이 바뀌어도 버튼이 움직이지 않게 자리를 넓게 잡아요. */
    text: String? = null,
) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MumchitColors.Gray50).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = MumchitColors.Fg)
        TextButton(onClick = { onChange((value - step).coerceAtLeast(min)) }, enabled = value > min) { UiIcon(MIcon.Minus, if (value > min) MumchitColors.Fg else MumchitColors.Disabled, size = 20.dp) }
        Text(text ?: "$value", fontSize = if (text != null) 16.sp else 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(if (text != null) 88.dp else 32.dp), textAlign = TextAlign.Center)
        TextButton(onClick = { onChange((value + step).coerceAtMost(max)) }, enabled = value < max) { UiIcon(MIcon.Plus, if (value < max) MumchitColors.Fg else MumchitColors.Disabled, size = 20.dp) }
    }
}

enum class PermissionState { GRANTED, NEEDED }

@Composable
fun UiPermissionRow(title: String, detail: String, state: PermissionState, onClick: () -> Unit, grantedLabel: String) {
    Row(Modifier.fillMaxWidth().clickable(enabled = state == PermissionState.NEEDED, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MumchitColors.Fg)
            Text(detail, fontSize = 13.sp, color = MumchitColors.FgTertiary)
        }
        if (state == PermissionState.GRANTED) {
            Text(grantedLabel, fontSize = 13.sp, color = MumchitColors.SkyText, fontWeight = FontWeight.Bold)
        } else {
            UiIcon(MIcon.ChevronRight, MumchitColors.FgTertiary, size = 20.dp)
        }
    }
}

@Composable
fun UiCallout(title: String?, body: String, modifier: Modifier = Modifier, brand: Boolean = false, icon: MIcon = MIcon.Info) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (brand) MumchitColors.SelectedBg else MumchitColors.Gray50).padding(14.dp)) {
        UiIcon(icon, if (brand) MumchitColors.SkyText else MumchitColors.FgSecondary, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            if (title != null) Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.Fg)
            Text(body, fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgSecondary)
        }
    }
}

@Composable
fun UiBubble(text: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(MumchitColors.White).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text, fontSize = 14.sp, color = MumchitColors.Fg, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/**
 * 쉼이 오른쪽에 두는 말풍선. 꼬리가 왼쪽의 쉼이를 가리켜요.
 * 흰 화면에서도 보이도록 하늘색 바탕을 써요. 안내하는 말이라 길어져도 자르지 않아요.
 */
@Composable
fun UiSideBubble(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(SideBubbleShape).background(MumchitColors.SkyCard)
            .padding(start = SideBubbleShape.TailWidth + 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = MumchitColors.Fg)
    }
}

/** 왼쪽에 꼬리가 달린 둥근 네모. 꼬리 높이는 위에서부터 재서, 글이 여러 줄이어도 쉼이 얼굴 옆에 있어요. */
private object SideBubbleShape : Shape {
    val TailWidth = 8.dp
    private val TailCenter = 20.dp
    private val TailHalf = 6.dp
    private val Radius = 14.dp

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val left = TailWidth.toPx()
        val center = TailCenter.toPx()
        val half = TailHalf.toPx()
        val body = Path().apply { addRoundRect(RoundRect(left, 0f, size.width, size.height, CornerRadius(Radius.toPx()))) }
        val tail = Path().apply {
            moveTo(left + 1f, center - half)
            lineTo(0f, center)
            lineTo(left + 1f, center + half)
            close()
        }
        Outline.Generic(Path.combine(PathOperation.Union, body, tail))
    }
}

enum class Mood(@DrawableRes val res: Int) {
    CALM(R.drawable.shimi_calm), STOP(R.drawable.shimi_stop), BREATHE(R.drawable.shimi_breathe),
    WORRIED(R.drawable.shimi_worried), CHEER(R.drawable.shimi_cheer), CHEER2(R.drawable.shimi_cheer2),
}

/** 쉼이 */
@Composable
fun Mascot(mood: Mood, sizeDp: Int, modifier: Modifier = Modifier) {
    Image(painterResource(mood.res), contentDescription = null, modifier = modifier.size(sizeDp.dp))
}

/**
 * 이름 로고. 한국어는 멈칫, 그 밖의 언어는 Restnote 그림을 써요(drawable-ko, drawable).
 * 크기는 홈 상단에 맞춘 값이고, 더 크게 쓸 때는 scale로 키워요.
 */
@Composable
fun BrandLogo(contentDescription: String, modifier: Modifier = Modifier, scale: Float = 1f) {
    val logo = painterResource(R.drawable.logo)
    val size = with(androidx.compose.ui.platform.LocalDensity.current) { (logo.intrinsicSize * scale).toDpSize() }
    Image(logo, contentDescription = contentDescription, modifier = modifier.size(size))
}

/** 앱 아이콘 자리. 아이콘이 없으면 첫 글자를 둥근 칸에 보여줘요. */
@Composable
fun UiAppInitial(label: String, color: Color = MumchitColors.Gray100, sizeDp: Int = 40) {
    Box(Modifier.size(sizeDp.dp).clip(RoundedCornerShape(10.dp)).background(color), contentAlignment = Alignment.Center) {
        Text(label.take(1), fontWeight = FontWeight.Bold, color = MumchitColors.FgSecondary)
    }
}

/** 설치된 앱의 실제 아이콘. 못 불러오면(지운 앱 등) 첫 글자 칸을 보여줘요. */
@Composable
fun UiAppIcon(pkg: String, label: String, sizeDp: Int = 40) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { sizeDp.dp.roundToPx() }
    val icon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, pkg, px) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap() }.getOrNull()
        }
    }
    val bmp = icon
    if (bmp != null) {
        Image(bmp, contentDescription = null, modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape((sizeDp * 0.27f).dp)))
    } else {
        UiAppInitial(label, sizeDp = sizeDp)
    }
}

@Composable
fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun BottomArea(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}
