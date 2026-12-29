package app.mumchit.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import app.mumchit.core.account.Member
import app.mumchit.core.account.SocialRepository
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.MumchitDatabase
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
import app.mumchit.core.design.SceneSheet
import app.mumchit.core.design.SceneSky
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiBubble
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiPageHeading
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiStepper
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.design.playerTint
import app.mumchit.core.design.sceneSky
import app.mumchit.core.model.Josa
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** 나를 포함해 한 도전에 모일 수 있는 사람 수(기능 명세 8장). 요금제와는 상관없어요. */
private const val ROOM_SEATS = 6

/** "인스타그램 7일, 덜 연 사람이 이겨요" */
@Composable
private fun roomLine(c: Challenge) =
    stringResource(R.string.room_sub, c.creator?.appLabel.orEmpty(), c.days, criterionName(c.criterion))

/** ChallengeRoom: 누구와 같이 줄일까요? 링크와 연결된 사람을 한 화면에서 불러요. */
@Composable
fun ChallengeRoomScreen(id: String, myId: String, onDone: () -> Unit, onPlus: () -> Unit) {
    TrackScreen("ChallengeRoom")
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    var challenge by remember { mutableStateOf<Challenge?>(null) }
    var friends by remember { mutableStateOf<List<Friend>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf<String?>(null) }
    var locked by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    LaunchedEffect(reload) {
        runCatching { repo.list().first { it.id == id } }.onSuccess { challenge = it }.onFailure { error = it }
        runCatching { SocialRepository.get(context).friends() }.onSuccess { friends = it }
    }
    val c = challenge
    val others = c?.others(myId).orEmpty()
    val gate = remember { EntitlementRepository.get(context).gate() }

    fun failed(e: Throwable) { if ((e as? ApiException)?.code == "FEATURE_LOCKED") locked = true else error = e }
    /** 한 사람까지는 누구나 초대해요. 두 번째부터 여럿이 도전 만들기 기능이 필요해요. */
    fun canInviteMore() = others.isEmpty() || gate.check(Feature.GROUP_CHALLENGE_CREATE) == GateResult.Allowed

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onDone)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiPageHeading(stringResource(R.string.room_title), c?.let { roomLine(it) })
            Gap(12)
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.SelectedBg).padding(16.dp)) {
                Text(stringResource(R.string.room_link_head), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Gap(12)
                ShareActions(stringResource(R.string.invite_kakao), {
                    if (!canInviteMore()) throw ApiException("FEATURE_LOCKED", 402)
                    val now = challenge ?: throw ApiException("CHALLENGE_EXPIRED", 410)
                    challengeShare(context, now, now.me(myId))
                }, ::failed, onShared = { reload++ }, shareLabel = stringResource(R.string.invite_link), what = "challenge")
            }
            if (friends.isNotEmpty()) {
                Gap(24)
                Text(stringResource(R.string.my_people), Modifier.padding(horizontal = 16.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Gap(4)
                friends.forEach { f ->
                    val m = others.firstOrNull { it.userId == f.id }
                    PersonRow(f.nickname, null, playerTint(f.id)) {
                        UiButton(
                            stringResource(when (m?.accept) { null -> R.string.room_invite; "accepted" -> R.string.member_joined; else -> R.string.room_invited }),
                            {
                                if (!canInviteMore()) { locked = true; return@UiButton }
                                sending = f.id; error = null
                                scope.launch {
                                    runCatching { repo.invite(id, f.id) }.onSuccess { reload++ }.onFailure(::failed)
                                    sending = null
                                }
                            },
                            Modifier.width(if (m == null) 72.dp else 104.dp), variant = ButtonVariant.WEAK, large = false,
                            enabled = c != null && m == null && sending == null && others.size < ROOM_SEATS - 1, loading = sending == f.id,
                        )
                    }
                }
            }
            error?.let { Text(challengeError(it), Modifier.padding(16.dp), fontSize = 13.sp, color = MumchitColors.CriticalText) }
            Gap(16)
        }
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.room_seats, ROOM_SEATS), fontSize = 13.sp, color = MumchitColors.FgSecondary)
            Gap(10)
            UiButton(stringResource(R.string.done), onDone)
        }
    }
    if (locked) GroupLockedSheet(others.firstOrNull()?.nickname.orEmpty(), onDismiss = { locked = false }, onPlus = { locked = false; onPlus() })
}

/** ChallengeRoomLimit: 두 번째 사람을 부를 때만 보여줘요. */
@Composable
private fun GroupLockedSheet(name: String, onDismiss: () -> Unit, onPlus: () -> Unit) {
    val context = LocalContext.current
    val under14 by remember { AccountRepository.get(context).under14 }.collectAsState(initial = false)
    MumchitSheet(onDismiss, footer = {
        // 만 14세 미만에게는 유료 안내를 보여주지 않아요.
        if (!under14) UiButton(stringResource(R.string.group_locked_plus), onPlus)
        UiButton(stringResource(R.string.group_locked_two, Josa.gwaWa(name)), onDismiss, variant = if (under14) ButtonVariant.NEUTRAL else ButtonVariant.GHOST, large = under14)
    }) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(if (under14) R.string.group_locked_title_child else R.string.group_locked_title), fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
            Gap(8)
            Text(stringResource(if (under14) R.string.group_locked_body_child else R.string.group_locked_body, name), fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary)
        }
    }
}

@Composable
internal fun PersonRow(name: String, detail: String?, tint: PlayerTint, highlight: Boolean = false, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayerAvatar(tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 16.sp)
            if (detail != null) Text(detail, fontSize = 13.sp, color = if (highlight) MumchitColors.SkyText else MumchitColors.FgTertiary)
        }
        trailing()
    }
}

@Composable
private fun memberLine(c: Challenge, m: Member) = stringResource(when {
    m.userId == c.creatorId -> R.string.member_creator
    m.accept != "accepted" -> R.string.member_waiting
    m.via == "link" -> R.string.member_joined_link
    else -> R.string.member_joined
})

/** ChallengeGather: 만든 사람이 보는 모으는 중인 도전. 시작 전까지 더 부르고, 빼고, 시작해요. */
@Composable
fun ChallengeGatherScreen(challenge: Challenge, myId: String, onBack: () -> Unit, onInvite: () -> Unit, onChanged: () -> Unit) {
    TrackScreen("ChallengeGather")
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    var c by remember(challenge) { mutableStateOf(challenge) }
    var menu by remember { mutableStateOf<Member?>(null) }
    var confirmStart by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val joined = c.joined.size
    val waiting = c.waitingFor
    // 초대하고 돌아왔거나 목록을 받은 뒤에 누가 답했을 수 있어요.
    LifecycleResumeEffect(challenge.id) {
        val job = scope.launch {
            runCatching { repo.list() }.getOrNull()?.firstOrNull { it.id == c.id }?.let { c = it; if (!it.gathering) onChanged() }
        }
        onPauseOrDispose { job.cancel() }
    }

    /** 시작과 없애기는 화면을 닫고, 나머지는 목록만 새로 받아요. */
    fun act(close: Boolean, block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            runCatching {
                block()
                if (!close) repo.list().firstOrNull { it.id == c.id }?.let { c = it }
            }.onSuccess { if (close || !c.gathering) onChanged() }.onFailure { error = it }
            busy = false
        }
    }

    val tints = c.tints(myId)
    Column(Modifier.fillMaxSize().sceneSky(SceneSky.DAY)) {
        UiTopNav(onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SceneHeader(when {
                joined >= 2 -> stringResource(R.string.gather_title, joined)
                waiting.size == 1 -> stringResource(R.string.gather_wait_one, waiting.first().nickname)
                waiting.isNotEmpty() || c.viaLink -> stringResource(R.string.gather_wait)
                else -> stringResource(R.string.gather_empty)
            }, roomLine(c))
            Gap(20)
            LobbyScene(c, myId, onAdd = onInvite)
            Gap(24)
            SceneSheet {
                PersonRow(stringResource(R.string.me), stringResource(R.string.member_creator), MyTint)
                c.others(myId).forEach { m ->
                    PersonRow(m.nickname, memberLine(c, m), tints.getValue(m.userId), highlight = m.accept == "accepted") {
                        IconButton(onClick = { menu = m }) {
                            UiIcon(MIcon.More, MumchitColors.FgTertiary, contentDescription = stringResource(R.string.more_of, m.nickname))
                        }
                    }
                }
                c.bet?.let { Gap(12); BetCard(stringResource(R.string.bet_loser, it), Modifier.padding(horizontal = 16.dp)) }
                error?.let { Text(challengeError(it), Modifier.padding(16.dp), fontSize = 13.sp, color = MumchitColors.CriticalText) }
            }
        }
        Column(Modifier.fillMaxWidth().background(MumchitColors.White).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (joined >= 2) {
                Text(stringResource(R.string.gather_note), Modifier.padding(bottom = 6.dp), fontSize = 13.sp, color = MumchitColors.FgSecondary)
                UiButton(stringResource(R.string.gather_start, joined), { confirmStart = true }, enabled = !busy)
            } else if (waiting.isNotEmpty() && !c.viaLink) {
                Text(stringResource(R.string.gather_auto), Modifier.padding(bottom = 6.dp), fontSize = 13.sp, color = MumchitColors.FgSecondary)
            }
            UiButton(stringResource(R.string.gather_cancel), { confirmCancel = true }, variant = ButtonVariant.GHOST, large = false, enabled = !busy)
        }
    }

    if (confirmStart) MumchitSheet({ confirmStart = false }, footer = {
        UiButton(stringResource(R.string.gather_start, joined), { confirmStart = false; act(true) { repo.start(c.id) } })
        UiButton(stringResource(R.string.gather_wait_more), { confirmStart = false }, variant = ButtonVariant.GHOST, large = false)
    }) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.gather_start_q, joined), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Gap(8)
            val left = when (waiting.size) {
                0 -> ""
                1 -> stringResource(R.string.gather_start_left_one, waiting.first().nickname) + " "
                else -> stringResource(R.string.gather_start_left_many, waiting.first().nickname, waiting.size - 1) + " "
            }
            Text(left + stringResource(R.string.gather_start_body), fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary)
        }
    }
    if (confirmCancel) ConfirmDialog(stringResource(R.string.gather_cancel_q), stringResource(if (c.others(myId).isEmpty()) R.string.gather_cancel_alone else R.string.gather_cancel_body),
        stringResource(R.string.gather_cancel), onDismiss = { confirmCancel = false }) { confirmCancel = false; act(true) { repo.cancel(c.id) } }
    menu?.let { m ->
        ChallengeMemberSheet(m, memberLine(c, m), tints.getValue(m.userId), onDismiss = { menu = null },
            onRemove = { menu = null; act(false) { repo.removeMember(c.id, m.userId) } },
            onBlock = { menu = null; act(false) { SocialRepository.get(context).block(m.userId) } })
    }
}

/** ChallengeMemberSheet: 모으는 중인 사람 한 명. 링크로 모르는 사람이 들어왔을 때도 여기서 빼고 차단하고 신고해요. */
@Composable
private fun ChallengeMemberSheet(m: Member, line: String, tint: PlayerTint, onDismiss: () -> Unit, onRemove: () -> Unit, onBlock: () -> Unit) {
    var blocking by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    MumchitSheet(onDismiss) {
        PersonRow(m.nickname, line, tint)
        if (m.accept == "accepted") SheetRow(stringResource(R.string.member_remove), stringResource(R.string.member_remove_detail), onRemove)
        else SheetRow(stringResource(R.string.member_withdraw), stringResource(R.string.member_withdraw_detail), onRemove)
        SheetRow(stringResource(R.string.block), stringResource(R.string.block_detail)) { blocking = true }
        SheetRow(stringResource(R.string.report), stringResource(R.string.report_detail)) { reporting = true }
        UiTextLink(stringResource(R.string.close), onDismiss)
        Gap(16)
    }
    if (blocking) ConfirmDialog(stringResource(R.string.block_q, Josa.eulReul(m.nickname)), stringResource(R.string.block_body, m.nickname),
        stringResource(R.string.block), onDismiss = { blocking = false }, onConfirm = onBlock)
    if (reporting) ReportSheet(Friend(m.userId, m.nickname), onDismiss = { reporting = false }) { onDismiss() }
}

/** 받은 도전에 보여줄 내용. 알림으로 왔든 링크로 왔든 같은 화면이에요. */
internal data class JoinInfo(
    val maker: String, val app: String?, val label: String, val days: Int, val criterion: String, val bet: String?, val gathered: Int,
    /** 도전에서 다음 하루가 시작되는 시각 */
    val dayStartAt: Instant?,
)

/**
 * ChallengeInvite: 받은 도전. 참여하기 전에 이기는 기준, 내기, 무엇이 누구에게 보이는지 다 알려줘요.
 * 다른 앱은 목표 지킨 날로 겨룰 때만 골라요(횟수는 앱이 다르면 비교할 수 없어요).
 * onJoin은 실패하면 오류를 던져요. okBlocked는 차단한 사람이 있다는 안내를 확인했다는 뜻이에요.
 */
@Composable
internal fun ChallengeInviteScreen(
    info: JoinInfo, onBack: (() -> Unit)?, onLater: () -> Unit,
    onJoin: suspend (app: String, label: String, goal: Int?, okBlocked: Boolean) -> Unit,
) {
    TrackScreen("ChallengeInvite")
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val apps by db.restrictedApps().observeAll().collectAsState(initial = null)
    val byGoal = info.criterion == "goal_days"
    var app by remember { mutableStateOf(info.app to info.label) }
    var goal by remember { mutableIntStateOf(GOAL_DEFAULT) }
    var pick by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val label = app.second

    fun join(okBlocked: Boolean) {
        val pkg = app.first ?: return
        busy = true; error = null
        scope.launch {
            runCatching { onJoin(pkg, label, if (byGoal) goal else null, okBlocked) }
                .onFailure { if ((it as? ApiException)?.code == "BLOCKED_MEMBER") blocked = true else error = it }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().sceneSky(SceneSky.DAY)) {
        UiTopNav(onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                UiBubble(stringResource(R.string.invite_bubble, info.maker))
                Gap(4)
                WelcomeScene(bleed = 16.dp)
                Gap(4)
                Text(stringResource(R.string.invite_head, info.label, info.days), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                // 혼자일 때는 "1명이 모였어요"라고 하지 않아요.
                if (info.gathered >= 2) {
                    Gap(6)
                    Text(stringResource(R.string.invite_gathered, info.gathered), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                }
            }
            Gap(20)
            SceneSheet {
                info.bet?.let { BetCard(stringResource(R.string.bet_loser, it), Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) }
                UiListRow(stringResource(R.string.create_criterion), value = criterionName(info.criterion))
                DayStartRow(info.dayStartAt)
                UiListRow(stringResource(R.string.visible), value = stringResource(R.string.visible_value, label))
                UiListRow(stringResource(R.string.visible_who), value = stringResource(R.string.visible_who_value))
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (byGoal) UiStepper(stringResource(R.string.daily_goal), goal, { goal = it }, GOAL_MIN, GOAL_MAX)
                    if (apps?.none { it.pkg == app.first } == true) {
                        UiCallout(null, stringResource(R.string.not_restricted, Josa.iGa(label), ChallengeRepository.DEFAULT_FREE_FOR_CHALLENGE))
                    }
                    error?.let {
                        val text = if ((it as? ApiException)?.code == "PRESET_ONLY") stringResource(R.string.err_preset_join) else challengeError(it)
                        Text(text, fontSize = 13.sp, color = MumchitColors.CriticalText)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(MumchitColors.White).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            UiButton(stringResource(R.string.join), { join(false) }, enabled = !busy && app.first != null, loading = busy)
            UiButton(stringResource(R.string.later_decline), onLater, variant = ButtonVariant.GHOST, large = false, enabled = !busy)
            if (byGoal) UiTextLink(stringResource(R.string.other_app), { pick = true })
        }
    }

    if (pick) MumchitSheet({ pick = false }) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.create_app), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.pick_note), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            val options = listOfNotNull(info.app?.let { it to info.label }) + apps.orEmpty().filter { it.enabled && it.pkg != info.app }.map { it.pkg to it.label }
            options.forEach { o ->
                UiSelectCard(if (o.first == info.app) stringResource(R.string.same_app, o.second) else o.second, { app = o; pick = false }, on = app.first == o.first, mode = SelectMode.RADIO)
            }
        }
    }
    if (blocked) AlertDialog(
        onDismissRequest = { blocked = false },
        title = { Text(stringResource(R.string.blocked_title)) },
        text = { Text(stringResource(R.string.blocked_body)) },
        confirmButton = { TextButton(onClick = { blocked = false; join(true) }) { Text(stringResource(R.string.join)) } },
        dismissButton = { TextButton(onClick = { blocked = false }) { Text(stringResource(R.string.cancel)) } },
        containerColor = MumchitColors.White,
    )
}

/** ChallengeJoined: 참여한 뒤 시작을 기다려요. 시작 전에는 취소할 수 있어요. */
@Composable
fun ChallengeJoinedScreen(c: Challenge, myId: String, onDone: () -> Unit) {
    TrackScreen("ChallengeJoined")
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val tints = c.tints(myId)
    Column(Modifier.fillMaxSize().sceneSky(SceneSky.DAY)) {
        UiTopNav(onBack = onDone)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SceneHeader(stringResource(R.string.joined_title), stringResource(R.string.joined_body, c.creator?.nickname.orEmpty()))
            Gap(20)
            LobbyScene(c, myId)
            Gap(24)
            SceneSheet {
                c.members.filter { it.accept != "declined" }.sortedBy { it.userId != c.creatorId }.forEach { m ->
                    PersonRow(if (m.userId == myId) stringResource(R.string.me) else m.nickname,
                        if (m.accept == "accepted" && m.userId != c.creatorId) stringResource(R.string.member_joined) else memberLine(c, m), tints.getValue(m.userId), highlight = m.accept == "accepted")
                }
                error?.let { Text(challengeError(it), Modifier.padding(16.dp), fontSize = 13.sp, color = MumchitColors.CriticalText) }
            }
        }
        Column(Modifier.background(MumchitColors.White).padding(16.dp)) {
            UiButton(stringResource(R.string.ok), onDone)
            UiButton(stringResource(R.string.joined_leave), {
                busy = true
                scope.launch {
                    runCatching { repo.respond(c.id, false, null, null, null) }.onSuccess { onDone() }.onFailure { error = it }
                    busy = false
                }
            }, variant = ButtonVariant.GHOST, large = false, enabled = !busy)
        }
    }
}

/** ChallengeLate: 이미 시작했거나 자리가 찬 도전. 만든 사람과 연결만 해 둘 수 있어요. */
@Composable
internal fun ChallengeLateScreen(maker: String, full: Boolean, connected: Boolean, onClose: () -> Unit, onConnect: suspend () -> Unit) {
    TrackScreen("ChallengeLate")
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<Throwable?>(null) }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(Mood.CALM, 140)
        Gap(16)
        Text(stringResource(if (full) R.string.late_full else R.string.late_started), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (!connected) {
            Gap(8)
            Text(stringResource(R.string.late_body, Josa.gwaWa(stringResource(R.string.nim, maker))), fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
        }
        failed?.let { Gap(8); Text(challengeError(it), fontSize = 13.sp, color = MumchitColors.CriticalText) }
        Gap(24)
        if (!connected) UiButton(stringResource(R.string.late_connect, Josa.gwaWa(maker)), {
            busy = true
            scope.launch { runCatching { onConnect() }.onFailure { failed = it }; busy = false }
        }, enabled = !busy, loading = busy)
        UiButton(stringResource(R.string.close), onClose, variant = if (connected) ButtonVariant.NEUTRAL else ButtonVariant.GHOST, large = connected)
    }
}
