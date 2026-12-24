package app.mumchit.feature.sentences

import androidx.compose.foundation.layout.width

import kotlinx.coroutines.flow.first

import app.mumchit.core.design.MumchitSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import app.mumchit.engine.BookSentence
import app.mumchit.engine.SentenceBook
import kotlinx.coroutines.launch

@Composable
private fun appsLine(s: SentenceEntity, apps: List<RestrictedAppEntity>): String {
    if (s.pkgs == null) return stringResource(R.string.all_apps)
    val labels = s.pkgList.mapNotNull { p -> apps.firstOrNull { it.pkg == p }?.label }
    return labels.ifEmpty { listOf(stringResource(R.string.all_apps)) }.joinToString(", ")
}

/** Sentences: 문장 탭 */
@Composable
fun SentencesScreen(onAll: () -> Unit, onWrite: () -> Unit, onEdit: (String) -> Unit, onPack: (english: Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val mine by db.sentences().observeAll().collectAsState(initial = emptyList())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val book = remember { SentenceBook.get(context) }
    val englishOpen = remember { EntitlementRepository.get(context).gate().check(Feature.ENGLISH_SENTENCES) == GateResult.Allowed }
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
            PackRow(stringResource(R.string.pack_default), stringResource(R.string.pack_default_detail, book.default.size), book.default) { onPack(false) }
            if (englishOpen) {
                Gap(16)
                PackRow(stringResource(R.string.pack_english), stringResource(R.string.pack_english_detail, book.english.size), book.english) { onPack(true) }
            }
            Gap(24)
        }
    }
}

/** MySentences: 내 문장 전체. 더보기에서 고치기, 끄기, 지우기(되돌리기 가능). 편집에서 여러 개를 지워요(MySentencesEdit). */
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
    var editing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    val snackbar = remember { SnackbarHostState() }
    val deletedMsg = stringResource(R.string.deleted)
    val deletedN = stringResource(R.string.deleted_n)
    val undo = stringResource(R.string.undo)
    val switchedMsg = stringResource(R.string.switched_to_default)
    val limitMsg = gate.limitOf(Feature.SENTENCES)?.let { stringResource(R.string.limit_note, it) }

    /** 지운 뒤: 되돌리기 스낵바. 내 문장만 쓰던 앱에 남은 문장이 없으면 기본 문장 모음으로 바꾸고 알려요(기능 명세 6.3). */
    fun deleteAll(list: List<SentenceEntity>) {
        scope.launch {
            list.forEach { db.sentences().delete(it.id) }
            val left = db.sentences().observeAll().first()
            val orphaned = apps.filter { a ->
                a.sourceMine && !a.sourceDefault && !a.sourceEnglish && left.none { it.enabled && it.appliesTo(a.pkg) }
            }
            orphaned.forEach { db.restrictedApps().upsert(it.copy(sourceDefault = true)) }
            val msg = if (list.size == 1) deletedMsg else deletedN.format(list.size)
            val r = snackbar.showSnackbar(msg, actionLabel = undo, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) {
                list.forEach { db.sentences().upsert(it) }
                orphaned.forEach { db.restrictedApps().upsert(it) }
            } else if (orphaned.isNotEmpty()) {
                snackbar.showSnackbar(switchedMsg.format(orphaned.joinToString(", ") { it.label }), duration = SnackbarDuration.Short)
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = MumchitColors.White) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            UiTopNav(
                onBack = if (editing) ({ editing = false; picked = emptySet() }) else onBack,
                title = if (editing) stringResource(R.string.picked_n, picked.size) else stringResource(R.string.mine),
                action = if (mine.isEmpty()) null else stringResource(if (editing) R.string.done else R.string.edit_mode),
                onAction = { editing = !editing; picked = emptySet() },
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (!editing) Text(stringResource(R.string.mine_all_detail), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp))
                mine.forEach { s ->
                    val on = s.id in picked
                    Row(
                        Modifier.fillMaxWidth()
                            .then(if (editing) Modifier.clickable { picked = if (on) picked - s.id else picked + s.id } else Modifier)
                            .padding(start = 16.dp, end = if (editing) 16.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (editing) {
                            app.mumchit.core.design.UiCheckbox(on = on)
                            Box(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f).then(if (editing) Modifier else Modifier.clickable { onEdit(s.id) }).padding(vertical = 12.dp)) {
                            Text(s.text, fontSize = 16.sp, lineHeight = 23.sp, color = if (s.enabled) MumchitColors.Fg else MumchitColors.FgTertiary)
                            Text(if (s.enabled) appsLine(s, apps) else stringResource(R.string.off), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                        }
                        if (!editing) IconButton(onClick = { menuFor = s }) {
                            app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.More, MumchitColors.FgSecondary, size = 20.dp,
                                contentDescription = stringResource(R.string.more))
                        }
                    }
                }
                if (!editing) Box(Modifier.padding(16.dp)) { UiButton(stringResource(R.string.write), onWrite, variant = ButtonVariant.WEAK, large = false) }
            }
            if (editing) {
                app.mumchit.core.design.BottomArea {
                    UiButton(stringResource(R.string.delete_n, picked.size), {
                        val list = mine.filter { it.id in picked }
                        editing = false; picked = emptySet()
                        deleteAll(list)
                    }, variant = ButtonVariant.CRITICAL, enabled = picked.isNotEmpty())
                }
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
                Text(stringResource(R.string.delete), fontSize = 16.sp, color = MumchitColors.CriticalWeakFg, modifier = Modifier.fillMaxWidth().clickable {
                    menuFor = null
                    deleteAll(listOf(s))
                }.padding(16.dp))
            }
        }
    }
}

/** 문장 탭의 문장 모음 하나. 앞의 세 문장을 미리 보여줘요. */
@Composable
private fun PackRow(title: String, detail: String, sentences: List<BookSentence>, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.ChevronRight, MumchitColors.FgTertiary, size = 20.dp)
        }
        Text(detail, fontSize = 13.sp, color = MumchitColors.FgTertiary)
        Gap(8)
        sentences.take(3).forEach { Text("“${it.text}”", fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(vertical = 2.dp)) }
    }
}

/** PackDetail: 문장 모음 상세. 문장이 많아서 화면에 보이는 줄만 그려요. */
@Composable
fun PackDetailScreen(english: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val sentences = remember { SentenceBook.get(context).let { if (english) it.english else it.default } }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(if (english) R.string.pack_english else R.string.pack_default))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(stringResource(if (english) R.string.pack_english_detail else R.string.pack_default_detail, sentences.size),
                        fontSize = 14.sp, color = MumchitColors.FgSecondary)
                    Gap(8)
                    Text(stringResource(if (english) R.string.pack_english_how else R.string.pack_how), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                    Gap(8)
                }
            }
            items(sentences) { s ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(s.text, fontSize = 16.sp, lineHeight = 23.sp)
                    s.meaning?.let { Text(it, fontSize = 14.sp, color = MumchitColors.FgSecondary) }
                    s.fullSource?.let {
                        Text(if (s.translated) stringResource(R.string.pack_translated, it) else it, fontSize = 13.sp, color = MumchitColors.FgTertiary)
                    }
                }
            }
        }
    }
}
