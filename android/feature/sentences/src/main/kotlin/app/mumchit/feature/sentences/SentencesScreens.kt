package app.mumchit.feature.sentences

import androidx.compose.foundation.layout.width

import app.mumchit.core.data.AppLanguage
import kotlinx.coroutines.flow.first

import app.mumchit.core.design.MumchitSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.Event
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SentenceEntity
import app.mumchit.core.data.SentencePackId
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiSwitch
import app.mumchit.core.design.UiSwitchRow
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.design.WordText
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import app.mumchit.engine.BookSentence
import app.mumchit.engine.SentenceBook
import app.mumchit.engine.SentencePick
import app.mumchit.engine.nameRes
import kotlinx.coroutines.launch

@Composable
private fun appsLine(s: SentenceEntity, apps: List<RestrictedAppEntity>): String {
    if (s.pkgs == null) return stringResource(R.string.all_apps)
    val labels = s.pkgList.mapNotNull { p -> apps.firstOrNull { it.pkg == p }?.label }
    return AppLanguage.join(LocalContext.current, labels.ifEmpty { listOf(stringResource(R.string.all_apps)) })
}

/** 연달아 눌러도 안내가 쌓이지 않게, 떠 있던 것을 닫고 보여줘요. */
private suspend fun SnackbarHostState.showOnce(message: String) {
    currentSnackbarData?.dismiss()
    showSnackbar(message, duration = SnackbarDuration.Short)
}

/** Sentences: 문장 탭. 멈칫 화면에 나올 문장을 미리 보고, 내 문장과 문장 모음을 여기서만 켜고 꺼요. */
@Composable
fun SentencesScreen(onAll: () -> Unit, onWrite: () -> Unit, onEdit: (String) -> Unit, onPack: (SentencePackId) -> Unit = {}) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val store = remember { SettingsStore(context) }
    val gate = remember { EntitlementRepository.get(context).gate() }
    val book = remember { SentenceBook.get(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val mine by db.sentences().observeAll().collectAsState(initial = emptyList())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val settings by store.settings.collectAsState(initial = null)
    val on = SentencePackId.enabled(settings?.sentencePacks, apps, AppLanguage.of(context))
    val keepOne = stringResource(R.string.keep_one)
    val limitMsg = gate.limitOf(Feature.SENTENCES)?.let { stringResource(R.string.limit_note, it) }

    fun toggleMine(s: SentenceEntity) {
        scope.launch {
            when {
                s.enabled && !SentenceRules.canTurnOff(mine, on) -> snackbar.showOnce(keepOne)
                !s.enabled && gate.check(Feature.SENTENCES, SentenceRules.enabledCount(mine)) != GateResult.Allowed -> limitMsg?.let { snackbar.showOnce(it) }
                else -> { db.sentences().upsert(s.copy(enabled = !s.enabled)); trackToggle(s) }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            UiTopNav(title = stringResource(R.string.sentences_title))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (settings != null) PreviewCard(mine, book.sentences(on))
                Gap(20)
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.mine), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onWrite) {
                        UiIcon(MIcon.Plus, MumchitColors.SkyText, size = 18.dp)
                        Text(stringResource(R.string.write_short), Modifier.padding(start = 4.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
                    }
                }
                if (mine.isEmpty()) {
                    Text(stringResource(R.string.mine_empty), fontSize = 14.sp, lineHeight = 21.sp, color = MumchitColors.FgSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(MumchitColors.Gray50).padding(16.dp))
                }
                mine.take(3).forEach { s ->
                    SentenceRow(s.text, appsLine(s, apps), s.enabled, bold = false, onClick = { onEdit(s.id) }, onToggle = { toggleMine(s) })
                }
                if (mine.isNotEmpty()) {
                    TextButton(onClick = onAll, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(stringResource(R.string.all_n, mine.size), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                    }
                }
                Gap(20)
                Text(stringResource(R.string.packs), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
                Text(stringResource(R.string.packs_detail), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                Gap(4)
                val language = AppLanguage.of(context)
                SentencePackId.available(language).forEachIndexed { i, id ->
                    if (i == 1) {
                        Text(stringResource(R.string.packs_books), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.FgSecondary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp))
                    }
                    if (id != SentencePackId.ENGLISH || id in on || id in SentencePackId.defaults(language) || gate.check(Feature.ENGLISH_SENTENCES) == GateResult.Allowed) {
                        SentenceRow(stringResource(id.nameRes), stringResource(id.quoteRes), id in on, bold = true, onClick = { onPack(id) }, onToggle = {
                            scope.launch {
                                if (id in on && !SentenceRules.canTurnOff(mine, on)) snackbar.showOnce(keepOne)
                                else { store.setSentencePacks(SentenceRules.toggled(on, id)); Track.log(Event.PACK_TOGGLE, "pack" to id.key, "on" to (id !in on)) }
                            }
                        })
                    }
                }
                Gap(24)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

private fun trackToggle(s: SentenceEntity) = Track.log(Event.SENTENCE_CHANGE, "what" to if (s.enabled) "off" else "on", "count" to 1)

/** 멈칫 화면에 나올 문장 미리보기. 켜둔 문장 중에서 골라요. */
@Composable
private fun PreviewCard(mine: List<SentenceEntity>, packs: List<BookSentence>) {
    val own = mine.filter { it.enabled }.map { it.text }
    val fromBook = packs.associateBy { it.text }
    val pools = listOf(own, packs.map { it.text }).filter { it.isNotEmpty() }
    var text by remember { mutableStateOf<String?>(null) }
    // 보고 있던 문장을 끄면 켜둔 문장으로 바꿔요.
    LaunchedEffect(pools) {
        if (text == null || pools.none { text in it }) text = SentencePick.pick(pools, 1).firstOrNull()
    }
    val shown = text
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MumchitColors.SkyCard)
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp)) {
            Text(stringResource(R.string.preview_title), Modifier.padding(end = 72.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyCardText)
            Column(Modifier.fillMaxWidth().heightIn(min = 92.dp).padding(top = 16.dp), verticalArrangement = Arrangement.Center) {
                WordText(shown.orEmpty(), fontSize = 18.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
                val from = if (shown == null) null else if (shown in own) stringResource(R.string.mine) else fromBook[shown]?.let { it.source ?: stringResource(SentencePackId.BASIC.nameRes) }
                Text(from.orEmpty(), Modifier.padding(top = 6.dp), fontSize = 13.sp, color = MumchitColors.FgSecondary)
            }
            TextButton(onClick = { text = SentencePick.pick(SentencePick.fresh(pools, listOfNotNull(shown), 1), 1).firstOrNull() },
                contentPadding = PaddingValues(horizontal = 0.dp)) {
                UiIcon(MIcon.Refresh, MumchitColors.SkyCardText, size = 16.dp)
                Text(stringResource(R.string.preview_next), Modifier.padding(start = 6.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyCardText)
            }
        }
        Mascot(Mood.CALM, 68, Modifier.align(Alignment.TopEnd).padding(end = 12.dp))
    }
}

/** 글자를 누르면 들어가고, 오른쪽 스위치로 바로 켜고 꺼요. */
@Composable
private fun SentenceRow(title: String, detail: String, on: Boolean, bold: Boolean, onClick: () -> Unit, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            Text(title, fontSize = if (bold) 17.sp else 16.sp, lineHeight = 24.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
            Text(detail, Modifier.padding(top = 2.dp), fontSize = if (bold) 14.sp else 13.sp, lineHeight = 20.sp,
                color = if (bold) MumchitColors.FgSecondary else MumchitColors.FgTertiary)
        }
        UiSwitch(on, { onToggle() }, label = stringResource(R.string.show_label, title))
    }
}

/** 문장 모음 이름 아래에 보여줄 대표 문장 */
private val SentencePackId.quoteRes: Int get() = when (this) {
    SentencePackId.BASIC -> R.string.pack_basic_quote
    SentencePackId.KOREAN -> R.string.pack_korean_quote
    SentencePackId.WORLD -> R.string.pack_world_quote
    SentencePackId.JAPANESE -> R.string.pack_japanese_quote
    SentencePackId.ENGLISH -> R.string.pack_english_quote
}

private val SentencePackId.detailRes: Int get() = when (this) {
    SentencePackId.BASIC -> R.string.pack_basic_detail
    SentencePackId.KOREAN -> R.string.pack_korean_detail
    SentencePackId.WORLD -> R.string.pack_world_detail
    SentencePackId.JAPANESE -> R.string.pack_japanese_detail
    SentencePackId.ENGLISH -> R.string.pack_english_detail
}

/** MySentences: 내 문장 전체. 더보기에서 고치기, 끄기, 지우기(되돌리기 가능). 편집에서 여러 개를 지워요(MySentencesEdit). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MySentencesScreen(onBack: () -> Unit, onWrite: () -> Unit, onEdit: (String) -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val store = remember { SettingsStore(context) }
    val gate = remember { EntitlementRepository.get(context).gate() }
    val settings by store.settings.collectAsState(initial = Settings())
    val keepOne = stringResource(R.string.keep_one)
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

    /** 지운 뒤: 되돌리기 스낵바. 켜둔 문장이 하나도 남지 않으면 기본 문장을 켜고 알려요(기능 명세 6.3). */
    fun deleteAll(list: List<SentenceEntity>) {
        scope.launch {
            list.forEach { db.sentences().delete(it.id) }
            Track.log(Event.SENTENCE_CHANGE, "what" to "delete", "count" to list.size)
            val left = db.sentences().observeAll().first()
            val before = store.settings.first().sentencePacks
            val none = SentencePackId.enabled(before, apps, AppLanguage.of(context)).isEmpty() && left.none { it.enabled }
            if (none) store.setSentencePacks(setOf(SentencePackId.BASIC.key))
            val msg = if (list.size == 1) deletedMsg else deletedN.format(list.size)
            val r = snackbar.showSnackbar(msg, actionLabel = undo, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) {
                list.forEach { db.sentences().upsert(it) }
                if (none) store.setSentencePacks(before)
            } else if (none) {
                snackbar.showSnackbar(switchedMsg, duration = SnackbarDuration.Short)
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
                            WordText(s.text, fontSize = 16.sp, lineHeight = 23.sp, color = if (s.enabled) MumchitColors.Fg else MumchitColors.FgTertiary)
                            Text(if (s.enabled) appsLine(s, apps) else stringResource(R.string.off), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                        }
                        if (!editing) IconButton(onClick = { menuFor = s }) {
                            app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.More, MumchitColors.FgSecondary, size = 20.dp,
                                contentDescription = stringResource(R.string.more))
                        }
                    }
                }
                if (!editing) Box(Modifier.padding(16.dp)) { UiButton(stringResource(R.string.write), onWrite, variant = ButtonVariant.WEAK) }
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
                        scope.launch {
                            if (s.enabled && !SentenceRules.canTurnOff(mine, SentencePackId.enabled(settings.sentencePacks, apps, AppLanguage.of(context)))) snackbar.showOnce(keepOne)
                            else { db.sentences().upsert(s.copy(enabled = !s.enabled)); trackToggle(s) }
                        }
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

/** PackDetail: 문장 모음 상세. 작가별로 묶어 보여주고, 문장이 많아서 화면에 보이는 줄만 그려요. */
@Composable
fun PackDetailScreen(pack: SentencePackId, onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val store = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val sentences = remember(pack) { SentenceBook.get(context)[pack] }
    val mine by db.sentences().observeAll().collectAsState(initial = emptyList())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val settings by store.settings.collectAsState(initial = Settings())
    val enabled = SentencePackId.enabled(settings.sentencePacks, apps, AppLanguage.of(context))
    val on = pack in enabled
    val without = apps.count { pack in it.packsOffSet }
    val showText = when {
        !on -> stringResource(R.string.pack_show_off)
        without == 0 -> stringResource(R.string.pack_show_on)
        without == apps.size -> stringResource(R.string.pack_show_none)
        else -> stringResource(R.string.pack_show_some, without)
    }
    val keepOne = stringResource(R.string.keep_one)

    // 작가 고르기는 한국 고전과 일본 고전에만 있어요. 다른 모음은 작가가 많고 한 명당 한두 문장이라 고르는 의미가 적어요.
    val filters = remember(pack) { if (pack == SentencePackId.KOREAN || pack == SentencePackId.JAPANESE) AuthorFilter.of(sentences) else emptyList() }
    var filter by remember(pack) { mutableStateOf<AuthorFilter?>(null) }
    val groups = remember(pack, filter) { sentences.filter { filter?.matches(it) ?: true }.groupBy { it.author } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            UiTopNav(onBack = onBack)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                        Text(stringResource(pack.nameRes), fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(pack.detailRes, sentences.size), Modifier.padding(top = 6.dp), fontSize = 14.sp, lineHeight = 21.sp, color = MumchitColors.FgSecondary)
                    }
                    Box(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(if (on) MumchitColors.SelectedBg else MumchitColors.Gray100)) {
                        UiSwitchRow(stringResource(R.string.pack_show), showText, on) {
                            scope.launch {
                                if (on && !SentenceRules.canTurnOff(mine, enabled)) snackbar.showOnce(keepOne)
                                else { store.setSentencePacks(SentenceRules.toggled(enabled, pack)); Track.log(Event.PACK_TOGGLE, "pack" to pack.key, "on" to !on) }
                            }
                        }
                    }
                }
                if (filters.isNotEmpty()) item {
                    LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { AuthorChip(stringResource(R.string.authors_all), filter == null) { filter = null } }
                        items(filters) { f ->
                            AuthorChip(if (f.author != null) stringResource(R.string.author_n, f.author, f.count) else stringResource(R.string.authors_other, f.count),
                                filter == f) { filter = f }
                        }
                    }
                }
                groups.forEach { (author, list) ->
                    if (author != null) item {
                        Text(author, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp))
                    }
                    items(list) { s ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            WordText(s.text, Modifier.padding(top = 14.dp), fontSize = 17.sp, lineHeight = 27.sp, fontWeight = FontWeight.Medium)
                            s.meaning?.let { WordText(it, Modifier.padding(top = 4.dp), fontSize = 14.sp, lineHeight = 21.sp, color = MumchitColors.FgSecondary) }
                            s.workLine?.let { Text(it, Modifier.padding(top = 4.dp), fontSize = 13.sp, color = MumchitColors.FgTertiary) }
                            Gap(14)
                            Box(Modifier.fillMaxWidth().height(1.dp).background(MumchitColors.Line))
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun AuthorChip(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.height(44.dp).clip(shape).background(if (on) MumchitColors.NeutralCta else MumchitColors.White)
            .border(1.dp, if (on) MumchitColors.NeutralCta else MumchitColors.Line, shape)
            .selectable(selected = on, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) MumchitColors.White else MumchitColors.Fg, maxLines = 1)
    }
}
