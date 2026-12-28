package app.mumchit.feature.sentences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.Event
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.data.Track
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiSideBubble
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

/** SentenceWrite(새로 쓰기)와 SentenceEdit(고치기). id가 null이면 새 문장이에요. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SentenceWriteScreen(id: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val gate = remember { EntitlementRepository.get(context).gate() }
    val scope = rememberCoroutineScope()
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val all by db.sentences().observeAll().collectAsState(initial = emptyList())
    var existing by remember { mutableStateOf<SentenceEntity?>(null) }
    var text by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(id) {
        if (id != null) {
            db.sentences().observeAll().first().firstOrNull { it.id == id }?.let {
                existing = it
                text = it.text
                selected = it.pkgList.toSet()
            }
        }
    }
    val suggestions = stringArrayResource(R.array.sentence_suggestions)
    val atLimit = id == null && gate.check(Feature.SENTENCES, SentenceRules.enabledCount(all)) is GateResult.AtLimit

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(if (id == null) R.string.write else R.string.edit_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(horizontal = 16.dp)) {
                Mascot(Mood.CALM, 64)
                // 쉼이 그림 양옆의 빈 자리만큼 당겨서 꼬리가 얼굴 가까이에 있어요.
                UiSideBubble(stringResource(R.string.write_bubble), Modifier.offset(x = (-4).dp).padding(top = 3.dp))
            }
            Gap(12)
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= SentenceRules.MAX_CHARS) text = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp).padding(horizontal = 16.dp),
                textStyle = TextStyle(fontSize = 18.sp, lineHeight = 27.sp),
                placeholder = { Text(stringResource(R.string.write_placeholder)) },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.write_hint), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.weight(1f))
                Text("${text.length} / ${SentenceRules.MAX_CHARS}", fontSize = 13.sp, color = MumchitColors.FgSecondary)
            }
            Gap(16)
            Text(stringResource(R.string.write_apps), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Gap(8)
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chipColors = FilterChipDefaults.filterChipColors(selectedContainerColor = MumchitColors.SelectedBg)
                FilterChip(selected = selected.isEmpty(), onClick = { selected = emptySet() }, label = { Text(stringResource(R.string.all_apps)) }, colors = chipColors)
                apps.forEach { a ->
                    FilterChip(
                        selected = a.pkg in selected,
                        onClick = { selected = if (a.pkg in selected) selected - a.pkg else selected + a.pkg },
                        label = { Text(a.label) }, colors = chipColors,
                    )
                }
            }
            Gap(16)
            Text(stringResource(R.string.write_stuck), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Gap(8)
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s -> SuggestionChip(onClick = { text = s }, label = { Text(s) }) }
            }
            if (atLimit) {
                Gap(16)
                Box(Modifier.padding(horizontal = 16.dp)) {
                    UiCallout(null, stringResource(R.string.limit_note, gate.limitOf(Feature.SENTENCES) ?: 0), brand = true)
                }
            }
            Gap(16)
        }
        Box(Modifier.padding(16.dp)) {
            UiButton(stringResource(R.string.save), {
                scope.launch {
                    val pkgs = SentenceRules.pkgsValue(selected)
                    db.sentences().upsert(
                        existing?.copy(text = text.trim(), pkgs = pkgs)
                            ?: SentenceEntity(id = UUID.randomUUID().toString(), text = text.trim(), pkgs = pkgs),
                    )
                    Track.log(Event.SENTENCE_CHANGE, "what" to if (existing == null) "add" else "edit", "count" to 1)
                    onBack()
                }
            }, enabled = SentenceRules.canSave(text) && !atLimit)
        }
    }
}
