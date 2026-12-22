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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 캔버스의 Ui* 컴포넌트를 Compose로 옮긴 것. 이름을 캔버스와 같게 둬요.

enum class ButtonVariant { NEUTRAL, BRAND, WEAK, GHOST, CRITICAL }

@Composable
fun UiButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.NEUTRAL,
    enabled: Boolean = true,
    large: Boolean = true,
) {
    val (bg, fg) = when (variant) {
        ButtonVariant.NEUTRAL -> MumchitColors.NeutralCta to MumchitColors.White
        ButtonVariant.BRAND -> MumchitColors.Sky to MumchitColors.Fg
        ButtonVariant.WEAK -> MumchitColors.Gray100 to MumchitColors.Fg
        ButtonVariant.GHOST -> Color.Transparent to MumchitColors.FgSecondary
        ButtonVariant.CRITICAL -> MumchitColors.Critical to MumchitColors.White
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(if (large) 52.dp else 40.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg, contentColor = fg,
            disabledContainerColor = MumchitColors.Gray100, disabledContentColor = MumchitColors.FgTertiary,
        ),
        elevation = null,
    ) { Text(label, fontSize = if (large) 16.sp else 14.sp, fontWeight = FontWeight.Bold) }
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
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = MumchitColors.Fg) }
        } else Spacer(Modifier.width(16.dp))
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
        if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = MumchitColors.White, modifier = Modifier.size(14.dp))
    }
    if (disabled) Unit
}

@Composable
fun UiStepper(label: String, value: Int, onChange: (Int) -> Unit, min: Int, max: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MumchitColors.Gray50).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = MumchitColors.Fg)
        TextButton(onClick = { onChange((value - 1).coerceAtLeast(min)) }, enabled = value > min) { Text("−", fontSize = 20.sp) }
        Text("$value", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
        TextButton(onClick = { onChange((value + 1).coerceAtMost(max)) }, enabled = value < max) { Text("+", fontSize = 20.sp) }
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
            Text("›", fontSize = 20.sp, color = MumchitColors.FgTertiary)
        }
    }
}

@Composable
fun UiCallout(title: String?, body: String, modifier: Modifier = Modifier, brand: Boolean = false) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (brand) MumchitColors.SelectedBg else MumchitColors.Gray50).padding(14.dp)) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = if (brand) MumchitColors.SkyText else MumchitColors.FgTertiary, modifier = Modifier.size(18.dp))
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

enum class Mood(@DrawableRes val res: Int) {
    CALM(R.drawable.shimi_calm), STOP(R.drawable.shimi_stop), BREATHE(R.drawable.shimi_breathe),
    WORRIED(R.drawable.shimi_worried), CHEER(R.drawable.shimi_cheer), CHEER2(R.drawable.shimi_cheer2),
}

/** 쉼이 */
@Composable
fun Mascot(mood: Mood, sizeDp: Int, modifier: Modifier = Modifier) {
    Image(painterResource(mood.res), contentDescription = null, modifier = modifier.size(sizeDp.dp))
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
