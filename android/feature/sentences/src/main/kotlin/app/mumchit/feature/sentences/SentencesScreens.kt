package app.mumchit.feature.sentences

import app.mumchit.core.design.MumchitSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import kotlinx.coroutines.launch

@Composable
private fun appsLine(s: SentenceEntity, apps: List<RestrictedAppEntity>): String {
    if (s.pkgs == null) return stringResource(R.string.all_apps)
    val labels = s.pkgList.mapNotNull { p -> apps.firstOrNull { it.pkg == p }?.label }
    return labels.ifEmpty { listOf(stringResource(R.string.all_apps)) }.joinToString(", ")
}

/** Sentences: 문장 탭 */
@Composable
fun SentencesScreen(onAll: () -> Unit, onWrite: () -> Unit, onEdit: (String) -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val mine by db.sentences().observeAll().collectAsState(initial = emptyList())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val defaults = stringArrayResource(app.mumchit.engine.R.array.default_sentences)
    val enabled = mine.filter { it.enabled }

    Column(Modifier.fillMaxSize()) {
        UiTopNav(title = stringResource(R.string.sentences_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                UiCallout(stringResource(R.string.sentences_head), stringResource(R.string.sentences_head_detail, enabled.size), brand = true)
            }
            Gap(20)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.mine), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (mine.isNotEmpty()) TextButton(onClick = onAll) { Text(stringResource(R.string.all_n, mine.size), color = MumchitColors.FgSecondary) }
            }
            if (mine.isEmpty()) {
                Text(stringResource(R.string.mine_empty), fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(16.dp))
            }
            enabled.take(3).forEach { s ->
                Column(Modifier.fillMaxWidth().clickable { onEdit(s.id) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(s.text, fontSize = 16.sp, lineHeight = 23.sp)
                    Text(appsLine(s, apps), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                }
            }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                UiButton(stringResource(R.string.write), onWrite, variant = ButtonVariant.WEAK, large = false)
            }
            Gap(16)
            Box(Modifier.fillMaxWidth().height(8.dp).background(MumchitColors.Gray50))
            Gap(20)
            Text(stringResource(R.string.packs), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Text(stringResource(R.string.packs_detail), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp))
            Gap(12)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.pack_default), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.pack_default_detail, defaults.size), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                Gap(8)
                defaults.take(3).forEach { Text("“$it”", fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(vertical = 2.dp)) }
            }
            Gap(24)
        }
    }
}

/** MySentences: 내 문장 전체. 더보기에서 고치기, 끄기, 지우기(되돌리기 가능). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MySentencesScreen(onBack: () -> Unit, onWrite: () -> Unit, onEdit: (String) -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val gate = remember { EntitlementRepository.get(context).gate() }
    val scope = rememberCoroutineScope()
    val mine by db.sentences().observeAll().collectAsState(initial = emptyList())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    var menuFor by remember { mutableStateOf<SentenceEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val deletedMsg = stringResource(R.string.deleted)
    val undo = stringResource(R.string.undo)
    val limitMsg = gate.limitOf(Feature.SENTENCES)?.let { stringResource(R.string.limit_note, it) }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MumchitColors.White) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            UiTopNav(onBack = onBack, title = stringResource(R.string.mine))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.mine_all_detail), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp))
                mine.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { onEdit(s.id) }.padding(vertical = 12.dp)) {
                            Text(s.text, fontSize = 16.sp, lineHeight = 23.sp, color = if (s.enabled) MumchitColors.Fg else MumchitColors.FgTertiary)
                            Text(if (s.enabled) appsLine(s, apps) else stringResource(R.string.off), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                        }
                        IconButton(onClick = { menuFor = s }) { Text("⋯", fontSize = 20.sp, color = MumchitColors.FgSecondary) }
                    }
                }
                Box(Modifier.padding(16.dp)) { UiButton(stringResource(R.string.write), onWrite, variant = ButtonVariant.WEAK, large = false) }
            }
        }
    }

    menuFor?.let { s ->
        MumchitSheet(onDismissRequest = { menuFor = null }) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(stringResource(R.string.edit), fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { menuFor = null; onEdit(s.id) }.padding(16.dp))
                val canTurnOn = s.enabled || gate.check(Feature.SENTENCES, SentenceRules.enabledCount(mine)) == GateResult.Allowed
                Text(
                    stringResource(if (s.enabled) R.string.turn_off else R.string.turn_on),
                    fontSize = 16.sp,
                    color = if (canTurnOn) MumchitColors.Fg else MumchitColors.Disabled,
                    modifier = Modifier.fillMaxWidth().clickable(enabled = canTurnOn) {
                        menuFor = null
                        scope.launch { db.sentences().upsert(s.copy(enabled = !s.enabled)) }
                    }.padding(16.dp),
                )
                if (!canTurnOn && limitMsg != null) Text(limitMsg, fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp))
                Text(stringResource(R.string.delete), fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable {
                    menuFor = null
                    scope.launch {
                        db.sentences().delete(s.id)
                        val r = snackbar.showSnackbar(deletedMsg, actionLabel = undo, duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) db.sentences().upsert(s)
                    }
                }.padding(16.dp))
            }
        }
    }
}
