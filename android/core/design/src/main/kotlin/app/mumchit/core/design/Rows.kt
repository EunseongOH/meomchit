package app.mumchit.core.design

import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 설정 목록 한 줄. 오른쪽에 값과 › 가 붙어요. [highlightDetail]은 새 버전처럼 지금 알아야 할 설명을 눈에 띄게 해요. */
@Composable
fun UiListRow(title: String, detail: String? = null, value: String? = null, onClick: (() -> Unit)? = null, titleColor: androidx.compose.ui.graphics.Color = MumchitColors.Fg, highlightDetail: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = MumchitType.Body1, fontWeight = FontWeight.Medium, color = titleColor)
            if (detail != null) Text(detail, fontSize = MumchitType.Caption1, fontWeight = if (highlightDetail) FontWeight.Bold else null,
                color = if (highlightDetail) MumchitColors.SkyText else MumchitColors.FgTertiary)
        }
        if (value != null) Text(value, Modifier.padding(start = 12.dp), fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary)
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            UiIcon(MIcon.ChevronRight, MumchitColors.FgTertiary, size = 20.dp)
        }
    }
}

/** 켜고 끄는 한 줄 */
@Composable
fun UiSwitchRow(title: String, detail: String? = null, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!on) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = MumchitType.Body1, fontWeight = FontWeight.Medium)
            if (detail != null) Text(detail, fontSize = MumchitType.Caption1, color = MumchitColors.FgTertiary)
        }
        UiSwitch(on, onChange)
    }
}

/** 스위치. 줄의 글자와 따로 누를 때는 [label]로 무엇을 켜는지 읽어 줘요. */
@Composable
fun UiSwitch(on: Boolean, onChange: (Boolean) -> Unit, label: String? = null) {
    Switch(
        checked = on, onCheckedChange = onChange,
        modifier = if (label == null) Modifier else Modifier.semantics { contentDescription = label },
        colors = SwitchDefaults.colors(checkedTrackColor = MumchitColors.Control, checkedThumbColor = MumchitColors.White),
    )
}

/** 하나를 고르는 아래 시트(OptPassTime, OptReentry, OptMeditation, OptEmergency, OptDayStart). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UiOptionSheet(
    title: String,
    description: String?,
    options: List<String>,
    details: List<String?> = emptyList(),
    selected: Int,
    saveLabel: String,
    onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
    onSave: (Int) -> Unit,
) {
    var pick by remember { mutableIntStateOf(selected.coerceAtLeast(0)) }
    MumchitSheet(onDismiss, footer = { extra?.invoke(); UiButton(saveLabel, { onSave(pick) }) }) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = MumchitType.Title2, fontWeight = FontWeight.Bold)
            if (description != null) Text(description, fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary)
            Gap(8)
            options.forEachIndexed { i, label ->
                UiSelectCard(label, { pick = i }, on = pick == i, detail = details.getOrNull(i), mode = SelectMode.RADIO)
            }
        }
    }
}

/**
 * 멈칫의 아래 시트. 열리면 바로 끝까지 올라와서 아래 버튼이 늘 보여요(반만 열린 상태를 쓰지 않아요).
 * 내용이 화면보다 길면 내용만 스크롤되고 footer는 아래에 붙어 있어요.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MumchitSheet(
    onDismissRequest: () -> Unit,
    footer: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val state = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = state,
        containerColor = MumchitColors.White,
        dragHandle = {
            androidx.compose.foundation.layout.Box(
                Modifier.padding(top = 12.dp, bottom = 16.dp).size(width = 36.dp, height = 4.dp)
                    .background(MumchitColors.Disabled, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
            )
        },
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(androidx.compose.foundation.rememberScrollState()), content = content)
        if (footer != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = footer)
        }
    }
}

/**
 * 값을 한 칸씩 올리고 내리는 조절기. 가운데 값은 너비를 고정해서 숫자가 바뀌어도 버튼이 움직이지 않아요.
 */
@Composable
fun UiStepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean,
    plusEnabled: Boolean,
    minusLabel: String,
    plusLabel: String,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Row(
        modifier.fillMaxWidth().background(MumchitColors.Gray50, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).padding(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        StepButton(MIcon.Minus, minusLabel, minusEnabled, onMinus)
        Text(
            value, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MumchitColors.Fg, maxLines = 1,
        )
        StepButton(MIcon.Plus, plusLabel, plusEnabled, onPlus)
    }
}

@Composable
private fun StepButton(symbol: MIcon, label: String, enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(44.dp).background(MumchitColors.White, androidx.compose.foundation.shape.CircleShape)
            .border(1.dp, MumchitColors.Line, androidx.compose.foundation.shape.CircleShape)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(enabled = enabled, onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        UiIcon(symbol, if (enabled) MumchitColors.Fg else MumchitColors.Disabled, size = 20.dp)
    }
}


/** 구역 사이 구분선. 위아래 여백을 같이 줘서 구역끼리는 떨어져 보이고, 구역 안 줄끼리는 붙어 보여요. */
@Composable
fun UiSectionDivider() {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().padding(vertical = 12.dp).height(8.dp).background(MumchitColors.Gray50),
    )
}
