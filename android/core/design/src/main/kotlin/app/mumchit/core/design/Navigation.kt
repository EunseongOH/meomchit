package app.mumchit.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 디자인 캔버스 UiBottomNav의 아이콘(24px, 선 1.8). 켜진 탭은 채울 수 있는 아이콘만 채워요. */
enum class NavIcon(val path: String, val fillable: Boolean) {
    Home("M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z", true),
    Records("M5 20V11M12 20V5M19 20v-6", false),
    Sentences("M4 5h16v11H9l-5 4z", true),
    Friends("M9 11a3.5 3.5 0 1 0 0-7a3.5 3.5 0 1 0 0 7M2.5 20c.6-3.6 3.3-6 6.5-6s5.9 2.4 6.5 6M16 4.5a3.3 3.3 0 0 1 0 6.3M18.5 14.3c1.7.9 2.8 3 3 5.7", false),
    Settings("M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1M5.3 18.7l2.1-2.1M16.6 7.4l2.1-2.1", false),
}

private fun navVector(icon: NavIcon, on: Boolean, color: Color): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        addPath(
            pathData = PathParser().parsePathString(icon.path).toNodes(),
            fill = if (on && icon.fillable) SolidColor(color) else null,
            stroke = SolidColor(color),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

data class NavItem(val icon: NavIcon, val label: String, val selected: Boolean, val onClick: () -> Unit)

/** 하단 내비게이션. 흰 바탕, 위쪽 1px 선, 켜진 탭은 진한 글자와 굵기로만 구분해요. */
@Composable
fun MumchitBottomNav(items: List<NavItem>) {
    Column(Modifier.fillMaxWidth().background(MumchitColors.White)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MumchitColors.Line))
        Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            items.forEach { item ->
                val color = if (item.selected) MumchitColors.Fg else MumchitColors.FgTertiary
                val vector = remember(item.icon, item.selected) { navVector(item.icon, item.selected, color) }
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = item.onClick),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Icon(vector, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(24.dp))
                    Text(item.label, fontSize = 12.sp, color = color, fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
