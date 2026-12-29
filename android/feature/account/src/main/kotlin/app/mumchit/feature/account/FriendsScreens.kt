package app.mumchit.feature.account

import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitSheet
import app.mumchit.core.design.MyTint
import app.mumchit.core.design.PlayerAvatar
import app.mumchit.core.design.PlayerTint
import app.mumchit.core.design.SceneSky
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiAppInitial
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.design.playerTint
import app.mumchit.core.design.sceneSky
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.account.Friend
import app.mumchit.core.account.GuardianTodo
import app.mumchit.core.account.InvitePreview
import app.mumchit.core.account.Presets
import app.mumchit.core.account.SocialRepository
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.model.Josa
import kotlinx.coroutines.launch

/** 응원 글자 수(화면 디자인의 직접 쓰기 30자) */
private const val CHEER_MAX = 30

/** 같이 탭에서 이어지는 화면으로 가는 길 */
class FriendsHomeActions(
    /** 같이 줄이기 시작. 사람을 정하고 시작하면 friend가 있어요. */
    val onCreate: (Friend?) -> Unit,
    val onOpen: (Challenge) -> Unit,
    /** 보호자 동의 부탁 열기 */
    val onGuardian: (GuardianTodo) -> Unit,
)

/** FriendInvite: 같이 탭 첫 화면. 초대, 함께하는 사람들, 도전을 한곳에서 봐요. */
@Composable
fun FriendsHomeScreen(actions: FriendsHomeActions, refreshKey: Int = 0, notice: String? = null) {
    TrackScreen("FriendInvite")
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    var friends by remember { mutableStateOf<List<Friend>?>(null) }
    var asks by remember { mutableStateOf<List<GuardianTodo>>(emptyList()) }
    var loadFailed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var manage by remember { mutableStateOf<Friend?>(null) }
    var cheerTo by remember { mutableStateOf<Friend?>(null) }
    var message by remember(notice) { mutableStateOf(notice) }
    var shareFailed by remember { mutableStateOf<Throwable?>(null) }
    val offline = stringResource(R.string.offline)

    val challengeRepo = remember { ChallengeRepository.get(context) }
    var challenges by remember { mutableStateOf<List<Challenge>>(emptyList()) }
    val myId = challengeRepo.myId()
    // 다른 앱(카카오톡)에 다녀오면 새로 받아요. 그 사이 초대를 받은 사람이 있을 수 있어요.
    LifecycleResumeEffect(Unit) { reload++; onPauseOrDispose { } }
    LaunchedEffect(reload, refreshKey) {
        runCatching { social.friends() }.onSuccess { friends = it; loadFailed = false }.onFailure { loadFailed = true }
        runCatching { challengeRepo.list() }.onSuccess { challenges = it }
        runCatching { AccountRepository.get(context).guardianAsksForMe() }.onSuccess { asks = it }
    }

    // 아무도 없으면 할 일은 초대 하나예요. 사람 목록과 앱 고르기는 연결된 뒤에 보여줘요.
    val alone = friends?.isEmpty() == true
    Column(Modifier.fillMaxSize().then(if (alone) Modifier.sceneSky(SceneSky.DAY, fade = true) else Modifier)) {
        UiTopNav(title = stringResource(R.string.friends_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            message?.let { Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) { UiCallout(null, it, icon = MIcon.Check) } }
            // 도전이 있으면 지금 누가 앞서는지가 먼저예요. 초대는 사람 목록 아래로 내려가요.
            if (myId != null) ChallengeCards(challenges, asks, myId, actions)
            if (alone) {
                WelcomeScene()
                Text(stringResource(R.string.alone_title), Modifier.fillMaxWidth().padding(horizontal = 16.dp), fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Gap(4)
                Text(stringResource(R.string.alone_body), Modifier.fillMaxWidth().padding(horizontal = 16.dp), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                Gap(20)
                InviteCard(true, { shareFailed = null }, { shareFailed = it }, shareFailed)
            }
            val list = friends
            if (!list.isNullOrEmpty() || loadFailed) {
                Gap(24)
                SectionTitle(stringResource(R.string.my_people))
            }
            when {
                loadFailed && list == null -> Text(offline, fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(16.dp))
                else -> list.orEmpty().forEach { f ->
                    val live = challenges.filter { c ->
                        (c.status == "active" || c.status == "waiting") && c.others(myId.orEmpty()).any { it.userId == f.id && !it.forfeited }
                    }
                    // 진행 중이어도 같은 사람과 다른 앱을 더 줄일 수 있어서 버튼은 늘 시작하기예요. 진행 상황은 아래 도전 목록에서 열어요.
                    PersonRow(f.nickname, when (live.size) {
                        0 -> null
                        1 -> liveLine(live.first())
                        else -> stringResource(R.string.live_line_many, live.size)
                    }, playerTint(f.id), highlight = true) {
                        UiButton(stringResource(R.string.challenge_do), { actions.onCreate(f) },
                            Modifier.width(100.dp), variant = ButtonVariant.WEAK, large = false)
                        IconButton(onClick = { manage = f }) {
                            UiIcon(MIcon.More, MumchitColors.FgTertiary, contentDescription = stringResource(R.string.more_of, f.nickname))
                        }
                    }
                }
            }
            if (!list.isNullOrEmpty()) {
                Gap(12)
                Box(Modifier.padding(horizontal = 16.dp)) { UiButton(stringResource(R.string.create_open), { actions.onCreate(null) }) }
            }
            if (friends != null && !alone) { Gap(24); InviteCard(false, { shareFailed = null }, { shareFailed = it }, shareFailed) }
            if (myId != null) EndedChallenges(challenges, myId, actions)
            Gap(24)
        }
    }

    manage?.let { f ->
        FriendManageSheet(f, onDismiss = { manage = null }, onCheer = { manage = null; cheerTo = f }) { manage = null; reload++ }
    }
    cheerTo?.let { f -> CheerSheet(f, onDismiss = { cheerTo = null }) { msg -> cheerTo = null; message = msg } }
}

/** 링크로 초대하는 카드 */
@Composable
private fun InviteCard(first: Boolean, onStart: () -> Unit, onFail: (Throwable) -> Unit, failed: Throwable?) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (first) MumchitColors.White else MumchitColors.SelectedBg).padding(16.dp)) {
        Text(stringResource(R.string.invite_card_title), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Gap(4)
        Text(stringResource(if (first) R.string.invite_card_body_first else R.string.invite_card_body), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgSecondary)
        Gap(12)
        ShareActions(stringResource(R.string.invite_kakao), { onStart(); friendShare(context) }, onFail,
            shareLabel = stringResource(R.string.invite_link), what = "friend")
        failed?.let { Gap(8); Text(challengeError(it), fontSize = 13.sp, color = MumchitColors.CriticalText) }
    }
}

/** "인스타그램 도전 중, 3일 남음" */
@Composable
private fun liveLine(c: Challenge): String {
    val label = c.creator?.appLabel.orEmpty()
    if (c.status == "waiting") return stringResource(R.string.live_line_waiting, label)
    return stringResource(R.string.live_line, label, c.daysLeft())
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp))

/** 같이 탭 위쪽의 도전: 받은 요청, 진행 중과 시작 대기, 모으는 중 */
@Composable
private fun ChallengeCards(list: List<Challenge>, asks: List<GuardianTodo>, myId: String, actions: FriendsHomeActions) {
    val received = list.filter { c -> c.status == "sent" && c.me(myId)?.accept == "pending" }
    val gathering = list.filter { c -> c.status == "sent" && c.me(myId)?.accept == "accepted" }
    val live = list.filter { it.status == "active" || it.status == "waiting" }.sortedBy { it.status != "active" }

    if (received.isNotEmpty() || asks.isNotEmpty()) {
        SectionTitle(stringResource(R.string.sec_received))
        asks.forEach { ask ->
            val detail = if (ask.mailHint == null) R.string.guardian_ask_row_detail else R.string.guardian_ask_row_mail
            SectionRow(stringResource(R.string.guardian_ask_row), stringResource(detail)) { actions.onGuardian(ask) }
        }
        received.forEach { c ->
            SectionRow(c.creator?.nickname.orEmpty(), stringResource(R.string.line_received, c.creator?.appLabel.orEmpty(), c.days), c.tints(myId)[c.creatorId]) { actions.onOpen(c) }
        }
        Gap(24)
    }
    if (live.isNotEmpty()) {
        SectionTitle(stringResource(R.string.sec_live))
        Gap(4)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            live.forEach { c -> ChallengeCard(c, myId, { actions.onOpen(c) }) }
        }
        Gap(24)
    }
    if (gathering.isNotEmpty()) {
        SectionTitle(stringResource(R.string.sec_gathering))
        gathering.forEach { c -> SectionRow(stringResource(R.string.challenge_title, c.creator?.appLabel.orEmpty(), c.days), gatherLine(c, myId)) { actions.onOpen(c) } }
        Gap(24)
    }
}

/** 최근에 끝난 도전 세 개. 이긴 도전에는 왕관을 씌워요. */
@Composable
private fun EndedChallenges(list: List<Challenge>, myId: String, actions: FriendsHomeActions) {
    val ended = list.filter { it.status == "finished" }.take(3)
    if (ended.isEmpty()) return
    Gap(24)
    SectionTitle(stringResource(R.string.sec_ended))
    ended.forEach { c ->
        SectionRow(stringResource(R.string.challenge_title, c.creator?.appLabel.orEmpty(), c.days), names(c, myId), MyTint, crown = c.me(myId)?.rank == 1, value = resultLabel(c, myId)) { actions.onOpen(c) }
    }
}

/** "민지와 함께", "민지 외 2명과 함께" */
@Composable
private fun names(c: Challenge, myId: String): String {
    val others = c.others(myId)
    val first = others.firstOrNull()?.nickname.orEmpty()
    return if (others.size > 1) stringResource(R.string.with_many, first, others.size - 1) else stringResource(R.string.with_one, Josa.gwaWa(first))
}

/** 모으는 중인 도전의 지금 상태. 다음에 무엇을 기다리는지 바로 알 수 있게 써요. */
@Composable
private fun gatherLine(c: Challenge, myId: String): String {
    val joined = c.joined.size
    val waiting = c.waitingFor.size
    return when {
        c.creatorId != myId -> stringResource(R.string.gather_line_member, c.creator?.nickname.orEmpty())
        joined >= 2 && waiting > 0 -> stringResource(R.string.gather_line_both, joined, waiting)
        joined >= 2 -> stringResource(R.string.gather_line_joined, joined)
        waiting > 0 -> stringResource(R.string.gather_line_waiting, waiting)
        c.viaLink -> stringResource(R.string.gather_line_link)
        else -> stringResource(R.string.gather_empty)
    }
}

@Composable
private fun SectionRow(title: String, line: String, tint: PlayerTint? = null, crown: Boolean = false, value: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (tint != null) {
            PlayerAvatar(tint, mood = if (value == null || crown) Mood.CHEER else Mood.CALM, crown = crown)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(line, fontSize = 13.sp, color = MumchitColors.FgTertiary)
        }
        if (value != null) Text(value, Modifier.padding(horizontal = 4.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (crown) MumchitColors.SkyText else MumchitColors.FgSecondary)
        UiIcon(MIcon.ChevronRight, MumchitColors.FgTertiary, size = 20.dp)
    }
}

private enum class Confirm { UNFRIEND, BLOCK, REPORT }

/** FriendManage + FriendUnfriendConfirm + FriendBlockConfirm + ReportSheet */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FriendManageSheet(friend: Friend, onDismiss: () -> Unit, onCheer: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val offline = stringResource(R.string.offline)
    val name = friend.nickname

    fun act(block: suspend () -> Unit) {
        scope.launch { runCatching { block() }.onSuccess { onChanged() }.onFailure { error = offline } }
    }

    MumchitSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                UiAppInitial(name, sizeDp = 48)
                Spacer(Modifier.width(12.dp))
                Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            SheetRow(stringResource(R.string.cheer_row), stringResource(R.string.cheer_row_detail), onCheer)
            SheetRow(stringResource(R.string.unfriend), stringResource(R.string.unfriend_detail)) { confirm = Confirm.UNFRIEND }
            SheetRow(stringResource(R.string.block), stringResource(R.string.block_detail)) { confirm = Confirm.BLOCK }
            SheetRow(stringResource(R.string.report), stringResource(R.string.report_detail)) { confirm = Confirm.REPORT }
            error?.let { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText, modifier = Modifier.padding(horizontal = 16.dp)) }
            UiTextLink(stringResource(R.string.close), onDismiss, Modifier.align(Alignment.CenterHorizontally))
        }
    }
    when (confirm) {
        Confirm.UNFRIEND -> ConfirmDialog(stringResource(R.string.unfriend_q, Josa.gwaWa(name)), stringResource(R.string.unfriend_body, name),
            stringResource(R.string.unfriend), onDismiss = { confirm = null }) { confirm = null; act { social.remove(friend.id) } }
        Confirm.BLOCK -> ConfirmDialog(stringResource(R.string.block_q, Josa.eulReul(name)), stringResource(R.string.block_body, name),
            stringResource(R.string.block), onDismiss = { confirm = null }) { confirm = null; act { social.block(friend.id) } }
        Confirm.REPORT -> ReportSheet(friend, onDismiss = { confirm = null }) { confirm = null; onChanged() }
        null -> Unit
    }
}

@Composable
internal fun SheetRow(title: String, detail: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, fontSize = 16.sp)
        Text(detail, fontSize = 13.sp, color = MumchitColors.FgTertiary)
    }
}

/** 되돌리기 어려운 동작이라 확인 버튼만 빨간색이에요. */
@Composable
internal fun ConfirmDialog(title: String, body: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = MumchitColors.CriticalText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        containerColor = MumchitColors.White,
    )
}

private val REPORT_REASONS = listOf("abuse" to R.string.reason_abuse, "offensive" to R.string.reason_offensive,
    "spam" to R.string.reason_spam, "other" to R.string.reason_other)

/** ReportSheet: 신고하기. 신고한 사실은 상대에게 알리지 않아요. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportSheet(friend: Friend, cheerId: String? = null, onDismiss: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf<String?>(null) }
    var alsoBlock by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val offline = stringResource(R.string.offline)
    MumchitSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.report_q, friend.nickname), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            REPORT_REASONS.forEach { (key, res) ->
                UiSelectCard(stringResource(res), { reason = key }, on = reason == key, mode = SelectMode.RADIO)
            }
            UiSelectCard(stringResource(R.string.report_also_block, friend.nickname), { alsoBlock = !alsoBlock }, on = alsoBlock, mode = SelectMode.CHECK)
            Text(stringResource(R.string.report_note, friend.nickname), fontSize = 13.sp, color = MumchitColors.FgTertiary)
            error?.let { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
            UiButton(stringResource(R.string.report), {
                val r = reason ?: return@UiButton
                scope.launch {
                    runCatching {
                        social.report(friend.id, r, cheerId)
                        if (alsoBlock) social.block(friend.id)
                    }.onSuccess { onDone() }.onFailure { error = offline }
                }
            }, enabled = reason != null)
        }
    }
}

/** CheerSheet: 응원 보내기. 친구마다 하루 1번(개발 스펙 7.1). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CheerSheet(friend: Friend, onDismiss: () -> Unit, onSent: (String) -> Unit) {
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    val scope = rememberCoroutineScope()
    val presets = remember { Presets.CHEER.all(context) }
    // 일본판은 준비된 응원만 보내요.
    val ownWords = !AppLanguage.isJapanese(context)
    val presetOnly = stringResource(R.string.err_preset_only)
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val sent = stringResource(R.string.cheer_sent, friend.nickname)
    val limit = stringResource(R.string.cheer_limit)
    val offline = stringResource(R.string.offline)
    MumchitSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.cheer_title, friend.nickname), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Gap(4)
            Text(stringResource(R.string.cheer_where, friend.nickname), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(12)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MumchitColors.SelectedBg)
                presets.forEach { p -> FilterChip(selected = text == p, onClick = { text = p }, label = { Text(p) }, colors = colors) }
            }
            Gap(8)
            if (ownWords) OutlinedTextField(text, { if (it.length <= CHEER_MAX) text = it }, Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.cheer_custom, CHEER_MAX)) }, singleLine = true)
            Text(stringResource(R.string.cheer_once), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(top = 4.dp))
            error?.let { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
            Gap(12)
            UiButton(stringResource(R.string.send), {
                busy = true
                scope.launch {
                    try {
                        social.cheer(friend.id, text.trim()); onSent(sent)
                    } catch (e: ApiException) {
                        error = when (e.code) { "CHEER_LIMIT" -> limit; "PRESET_ONLY" -> presetOnly; else -> offline }
                    } catch (_: Exception) {
                        error = offline
                    } finally {
                        busy = false
                    }
                }
            }, enabled = text.isNotBlank() && !busy)
        }
    }
}

/**
 * 링크로 받은 초대. 같이 하자는 초대는 바로 연결하고, 도전 초대는 받은 도전 화면(ChallengeInvite)을 보여줘요.
 * autoAccept: 로그인하기 전에 누가 초대했는지 이미 봤으면 같은 걸 또 묻지 않고 연결해요.
 */
@Composable
fun InviteReceivedScreen(code: String, autoAccept: Boolean, onDone: (connected: String?) -> Unit, onJoined: suspend (challengeId: String?) -> Unit) {
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    val challenges = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<InvitePreview?>(null) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    // 이미 연결된 사람의 도전이면 "연결하기"를 다시 권하지 않아요. 만든 사람은 닉네임으로 찾아요(닉네임은 겹치지 않아요).
    var connected by remember { mutableStateOf(false) }

    suspend fun connect(p: InvitePreview) {
        busy = true
        try {
            social.accept(code)
            onDone(p.inviterNickname.orEmpty())
        } catch (e: ApiException) {
            errorCode = e.code
        } catch (_: Exception) {
            errorCode = "OFFLINE"
        } finally {
            busy = false
        }
    }
    LaunchedEffect(code) {
        try {
            val p = social.preview(code)
            if (p.kind == "challenge") connected = runCatching { social.friends() }.getOrDefault(emptyList()).any { it.nickname == p.inviterNickname }
            if (p.kind == "friend" && p.valid && autoAccept) connect(p) else preview = p
        } catch (e: ApiException) {
            errorCode = e.code
        } catch (_: Exception) {
            errorCode = "OFFLINE"
        }
    }
    val p = preview
    val name = p?.inviterNickname.orEmpty()
    if (errorCode == null && p != null && p.kind == "challenge" && p.state != "closed") {
        if (p.state == "open") ChallengeInviteScreen(
            JoinInfo(name, p.appPackage, p.appLabel.orEmpty(), p.days ?: 0, p.criterion ?: "fewer_opens", p.bet, p.gathered ?: 1, p.dayStartAt),
            onBack = null, onLater = { onDone(null) },
        ) { app, label, goal, okBlocked ->
            try {
                social.accept(code, app, label, goal, challenges.baseline(app), okBlocked = okBlocked)
                onJoined(p.challengeId)
            } catch (e: ApiException) {
                // 보는 사이에 시작했거나 자리가 찼으면 그 화면으로 바꿔요.
                when (e.code) {
                    "ALREADY_STARTED" -> preview = p.copy(state = "started")
                    "GROUP_FULL" -> preview = p.copy(state = "full")
                    else -> if (inviteErrors[e.code] != null) errorCode = e.code else throw e
                }
            }
        } else ChallengeLateScreen(name, full = p.state == "full", connected = connected, onClose = { onDone(null) }) {
            social.accept(code, connectOnly = true)
            onDone(name)
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val failed = errorCode != null || (p != null && !p.valid)
        if (failed || p != null) {
            Mascot(if (failed) Mood.WORRIED else Mood.CHEER, 140)
            Gap(16)
        }
        when {
            failed -> {
                Text(stringResource(inviteError(errorCode)), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Gap(24)
                UiButton(stringResource(R.string.close), { onDone(null) })
            }
            p == null -> Unit
            else -> {
                Text(stringResource(R.string.invite_from, name), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Gap(8)
                Text(stringResource(R.string.invite_from_body), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                Gap(24)
                UiButton(stringResource(R.string.invite_accept, Josa.gwaWa(name)), { scope.launch { connect(p) } }, enabled = !busy, loading = busy)
                UiButton(stringResource(R.string.invite_later), { onDone(null) }, variant = ButtonVariant.GHOST, large = false)
            }
        }
    }
}

/** InviteUnavailable 문구. INVITE_BLOCKED도 "열 수 없는 초대예요"로만 보여줘요(개발 스펙 10장). */
private val inviteErrors = mapOf(
    "INVITE_TAKEN" to R.string.invite_taken,
    "INVITE_SELF" to R.string.invite_self,
    "INVITE_EXPIRED" to R.string.invite_expired,
    "INVITE_CANCELED" to R.string.invite_canceled,
    "INVITE_BLOCKED" to R.string.invite_unavailable,
    "OFFLINE" to R.string.offline,
)

private fun inviteError(code: String?) = inviteErrors[code] ?: R.string.invite_unavailable
