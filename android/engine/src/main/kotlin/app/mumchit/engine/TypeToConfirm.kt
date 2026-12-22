package app.mumchit.engine

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiTopNav

/**
 * 문장을 똑같이 따라 써야 다음으로 가는 화면. 제한 끄기(LoosenConfirm), 엄격 모드 쉬기(StrictPause),
 * 엄격 모드에서 규칙 풀기에 써요. 붙여넣기는 받지 않아요.
 */
@Composable
fun TypeToConfirm(
    title: String,
    body: String,
    target: String,
    confirmLabel: String,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    critical: Boolean = false,
) {
    var typed by remember { mutableStateOf("") }
    val total = Typing.length(target)
    val matched = Typing.matchedPrefix(target, typed)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        UiTopNav(onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Gap(6)
            Text(body, fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(20)
            Text(target, fontSize = 18.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
            Gap(16)
            OutlinedTextField(
                value = typed,
                onValueChange = { new -> if (Typing.acceptChange(typed, new)) typed = new },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.confirm_input)) },
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                isError = matched < Typing.length(typed),
            )
            Gap(6)
            Row {
                Text(stringResource(R.string.confirm_no_paste), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.weight(1f))
                Text("$matched / $total", fontSize = 13.sp, color = MumchitColors.FgSecondary)
            }
            Gap(24)
            UiButton(confirmLabel, onConfirm, enabled = Typing.isDone(target, typed),
                variant = if (critical) ButtonVariant.CRITICAL else ButtonVariant.NEUTRAL)
            Gap(24)
        }
    }
}
