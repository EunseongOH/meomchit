package app.mumchit.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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

/** 설정 목록 한 줄. 오른쪽에 값과 › 가 붙어요. */
@Composable
fun UiListRow(title: String, detail: String? = null, value: String? = null, onClick: (() -> Unit)? = null, titleColor: androidx.compose.ui.graphics.Color = MumchitColors.Fg) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = titleColor)
            if (detail != null) Text(detail, fontSize = 13.sp, color = MumchitColors.FgTertiary)
        }
        if (value != null) Text(value, fontSize = 15.sp, color = MumchitColors.FgSecondary)
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Text("›", fontSize = 18.sp, color = MumchitColors.FgTertiary)
        }
    }
}

/** 켜고 끄는 한 줄 */
@Composable
fun UiSwitchRow(title: String, detail: String? = null, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp)
            if (detail != null) Text(detail, fontSize = 13.sp, color = MumchitColors.FgTertiary)
        }
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MumchitColors.Sky, checkedThumbColor = MumchitColors.White),
        )
    }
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
    onSave: (Int) -> Unit,
) {
    var pick by remember { mutableIntStateOf(selected.coerceAtLeast(0)) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MumchitColors.White) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (description != null) Text(description, fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(4)
            options.forEachIndexed { i, label ->
                UiSelectCard(label, { pick = i }, on = pick == i, detail = details.getOrNull(i), mode = SelectMode.RADIO)
            }
            Gap(8)
            UiButton(saveLabel, { onSave(pick) })
        }
    }
}
