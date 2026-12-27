package app.mumchit.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.design.BottomArea
import app.mumchit.core.design.Gap
import app.mumchit.core.design.LegalDoc
import app.mumchit.core.design.LegalDocScreen
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCheckbox
import app.mumchit.core.design.UiPageHeading
import app.mumchit.core.design.UiTextLink

/**
 * BetaAgree: 테스트 기간에 처음 켤 때 베타 테스트 참여 약관에 동의를 받아요.
 * 책임이 생기는 중요한 내용은 전체 보기를 누르지 않아도 읽을 수 있게 화면에 바로 써요(약관의 규제에 관한 법률 제3조).
 */
@Composable
fun BetaAgreeScreen(onAgree: () -> Unit) {
    var checked by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf(false) }
    if (viewing) { LegalDocScreen(LegalDoc.Beta) { viewing = false }; return }
    Column(Modifier.fillMaxSize().background(MumchitColors.White)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Gap(32)
            UiPageHeading(stringResource(R.string.beta_title), stringResource(R.string.beta_sub))
            Gap(16)
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.Gray50).padding(16.dp)) {
                Point(R.string.beta_secret, R.string.beta_secret_body)
                Gap(16)
                Point(R.string.beta_copy, R.string.beta_copy_body)
                Gap(16)
                Point(R.string.beta_liable, R.string.beta_liable_body)
            }
            Gap(8)
            UiTextLink(stringResource(R.string.beta_full), { viewing = true })
        }
        BottomArea {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .toggleable(checked, role = Role.Checkbox) { checked = it }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.padding(end = 12.dp)) { UiCheckbox(checked) }
                Text(stringResource(R.string.beta_check), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            UiButton(stringResource(R.string.beta_agree), onAgree, enabled = checked)
            Text(stringResource(R.string.beta_note), Modifier.fillMaxWidth().padding(top = 8.dp), fontSize = 13.sp, lineHeight = 19.sp,
                color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Point(title: Int, body: Int) {
    Text(stringResource(title), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Gap(4)
    Text(stringResource(body), fontSize = 14.sp, lineHeight = 21.sp, color = MumchitColors.FgSecondary)
}
