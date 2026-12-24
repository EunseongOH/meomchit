package app.mumchit.feature.account

import app.mumchit.core.design.MumchitSheet
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.account.Friend
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiBubble
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiStepper
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.Josa
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlinx.datetime.number
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** 하루 목표 범위(목표 지킨 날 기준) */
private const val GOAL_MIN = 0
private const val GOAL_MAX = 30
private const val GOAL_DEFAULT = 5
private const val BET_MAX = 30

private val CHALLENGE_DAYS = listOf(3, 7, 14)

@Composable
internal fun criterionName(c: String) = stringResource(when (c) {
    "goal_days" -> R.string.crit_goal
    "most_reduced" -> R.string.crit_reduced
    else -> R.string.crit_fewer
})

@Composable
internal fun challengeError(e: Throwable): String = when ((e as? ApiException)?.code) {
    "APP_IN_OTHER_CHALLENGE" -> stringResource(R.string.err_app_in_other)
    "TOO_MANY_CHALLENGES" -> stringResource(R.string.err_too_many)
    "CHALLENGE_EXPIRED", "ALREADY_STARTED", "REQUEST_CLOSED" -> stringResource(R.string.err_closed)
    "GOAL_REQUIRED" -> stringResource(R.string.err_goal)
    "FEATURE_LOCKED" -> stringResource(R.string.err_locked)
    else -> stringResource(R.string.offline)
}

/** 날짜 범위 "12월 20일(일)부터 26일(토)까지" */
@Composable
internal fun rangeText(first: LocalDate?, days: Int): String {
    if (first == null) return stringResource(R.string.range_after_accept, days)
    val last = first.plus(DatePeriod(days = days - 1))
    val names = stringArrayResource(R.array.weekday_short)
    return stringResource(R.string.range, first.month.number, first.day, names[first.dayOfWeek.ordinal],
        last.day, names[last.dayOfWeek.ordinal])
}

/** ChallengeCreate: 1:1 도전 만들기 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChallengeCreateScreen(friends: List<Friend>, onBack: () -> Unit, onSent: () -> Unit) {
    var linkShare by remember { mutableStateOf<LinkShare?>(null) }
    linkShare?.let { ChallengeLinkShareScreen(it, onDone = onSent); return }
    val ctx = LocalContext.current
    val social = remember { app.mumchit.core.account.SocialRepository.get(ctx) }
    val shareTitle = stringResource(R.string.link_share_title)
    val linkMode = friends.isEmpty()
    val group = friends.size >= 2
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val db = remember { MumchitDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    var app by remember { mutableStateOf<RestrictedAppEntity?>(null) }
    var days by remember { mutableIntStateOf(7) }
    var criterion by remember { mutableStateOf("fewer_opens") }
    var goal by remember { mutableIntStateOf(GOAL_DEFAULT) }
    var bet by remember { mutableStateOf("") }
    var twoWeeks by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    LaunchedEffect(apps) { if (app == null) app = apps.firstOrNull { it.enabled } }
    // 링크 도전은 친구 기록을 몰라서 "더 줄인 사람"을 고를 수 없어요.
    LaunchedEffect(app) { twoWeeks = !linkMode && (app?.let { repo.hasTwoWeeks(it.pkg) } ?: false); if (!twoWeeks && criterion == "most_reduced") criterion = "fewer_opens" }
    val name = when {
        friends.size >= 2 -> stringResource(R.string.names_and_more, friends.first().nickname, friends.size - 1)
        else -> friends.firstOrNull()?.nickname.orEmpty()
    }
    val chipColors = FilterChipDefaults.filterChipColors(selectedContainerColor = MumchitColors.SelectedBg)

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.create_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                Text(if (linkMode) stringResource(R.string.link_create_head) else stringResource(R.string.create_to, name), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (linkMode) Text(stringResource(R.string.link_first_one), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                Gap(20)
                Label(stringResource(R.string.create_app))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    apps.filter { it.enabled }.forEach { a ->
                        FilterChip(selected = app?.pkg == a.pkg, onClick = { app = a }, label = { Text(a.label) }, colors = chipColors)
                    }
                }
                Gap(16)
                Label(stringResource(R.string.create_days))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CHALLENGE_DAYS.forEach { d ->
                        FilterChip(selected = days == d, onClick = { days = d }, label = { Text(stringResource(R.string.n_days, d)) }, colors = chipColors)
                    }
                }
                Gap(16)
                Label(stringResource(R.string.create_criterion))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiSelectCard(stringResource(R.string.crit_fewer), { criterion = "fewer_opens" }, detail = stringResource(R.string.crit_fewer_detail), on = criterion == "fewer_opens")
                    UiSelectCard(stringResource(R.string.crit_goal), { criterion = "goal_days" }, detail = stringResource(R.string.crit_goal_detail), on = criterion == "goal_days")
                    UiSelectCard(stringResource(R.string.crit_reduced), { criterion = "most_reduced" }, detail = stringResource(R.string.crit_reduced_detail),
                        on = criterion == "most_reduced", disabled = !twoWeeks)
                }
                if (criterion == "goal_days") {
                    Gap(8)
                    UiStepper(stringResource(R.string.daily_goal), goal, { goal = it }, GOAL_MIN, GOAL_MAX)
                }
                Gap(16)
                Label(stringResource(R.string.create_bet))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    stringArrayResource(R.array.bet_presets).forEach { b ->
                        FilterChip(selected = bet == b, onClick = { bet = if (bet == b) "" else b }, label = { Text(b) }, colors = chipColors)
                    }
                }
                OutlinedTextField(bet, { if (it.length <= BET_MAX) bet = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(stringResource(R.string.bet_placeholder)) })
                Gap(8)
                Text(stringResource(R.string.bet_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                Gap(8)
                if (group) Text(stringResource(R.string.group_rank_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                if (!linkMode) UiCallout(stringResource(R.string.fair_title), stringResource(R.string.fair_body, name))
                error?.let { Gap(8); Text(challengeError(it), fontSize = 13.sp, color = MumchitColors.CriticalText) }
                Gap(16)
            }
        }
        Box(Modifier.padding(16.dp)) {
            val shareText = stringResource(R.string.link_share_text, app?.label.orEmpty(), days)
            UiButton(if (linkMode) stringResource(R.string.link_make) else stringResource(R.string.create_send, name), {
                val a = app ?: return@UiButton
                busy = true; error = null
                scope.launch {
                    runCatching {
                        val id = repo.create(friends.map { it.id }, if (group) "group" else "duel", a.pkg, a.label, days, criterion, if (criterion == "goal_days") goal else null, bet.trim().ifEmpty { null })
                        if (linkMode) linkShare = LinkShare(a.label, days, criterion, social.createInvite(id).url, bet.trim().ifEmpty { null })
                    }.onSuccess { if (!linkMode) onSent() }.onFailure { error = it }
                    busy = false
                }
            }, enabled = app != null && !busy)
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
}

/** ChallengeInvite + ChallengeInviteAppPick: 받은 도전 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallengeInviteScreen(challenge: Challenge, myId: String, onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val db = remember { MumchitDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val creator = challenge.members.firstOrNull { it.userId == challenge.creatorId }
    val theirApp = creator?.app
    val theirLabel = creator?.appLabel ?: theirApp.orEmpty()
    var pick by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val name = creator?.nickname.orEmpty()
    val notRestricted = theirApp != null && apps.none { it.pkg == theirApp }

    fun respond(accept: Boolean, app: String?, label: String?, goal: Int?) {
        busy = true; error = null
        scope.launch {
            runCatching { repo.respond(challenge.id, accept, app, label, goal); repo.list() }
                .onSuccess { onDone() }.onFailure { error = it }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.invite_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                UiBubble(stringResource(R.string.invite_bubble, name))
                Mascot(Mood.CHEER, 120)
                Gap(12)
                Text(stringResource(R.string.invite_head, theirLabel, challenge.days), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Gap(12)
            UiListRow(stringResource(R.string.create_criterion), value = criterionName(challenge.criterion))
            challenge.bet?.let { UiListRow(stringResource(R.string.bet), value = it) }
            UiListRow(stringResource(R.string.visible), value = stringResource(R.string.visible_value, theirLabel))
            Column(Modifier.padding(16.dp)) {
                if (notRestricted) UiCallout(null, stringResource(R.string.not_restricted, Josa.iGa(theirLabel), ChallengeRepository.DEFAULT_FREE_FOR_CHALLENGE))
                error?.let { Gap(8); Text(challengeError(it), fontSize = 13.sp, color = MumchitColors.CriticalText) }
                Gap(16)
                UiButton(stringResource(R.string.accept), { respond(true, theirApp, theirLabel, null) }, enabled = !busy && theirApp != null)
                UiButton(stringResource(R.string.later_decline), { respond(false, null, null, null) }, variant = ButtonVariant.GHOST, large = false, enabled = !busy)
                UiTextLink(stringResource(R.string.other_app), { pick = true }, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }

    if (pick) {
        var chosen by remember { mutableStateOf(theirApp) }
        var goal by remember { mutableIntStateOf(GOAL_DEFAULT) }
        MumchitSheet(onDismissRequest = { pick = false }) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.create_app), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.pick_note, name, theirLabel), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                val options = (listOfNotNull(theirApp?.let { it to theirLabel }) + apps.filter { it.enabled && it.pkg != theirApp }.map { it.pkg to it.label })
                options.forEach { (pkg, label) ->
                    UiSelectCard(if (pkg == theirApp) stringResource(R.string.same_app, label) else label, { chosen = pkg }, on = chosen == pkg, mode = SelectMode.RADIO)
                }
                val different = chosen != theirApp
                if (different || challenge.criterion == "goal_days") UiStepper(stringResource(R.string.daily_goal), goal, { goal = it }, GOAL_MIN, GOAL_MAX)
                UiButton(stringResource(R.string.accept_this), {
                    pick = false
                    val label = options.firstOrNull { it.first == chosen }?.second
                    respond(true, chosen, label, if (different || challenge.criterion == "goal_days") goal else null)
                }, enabled = chosen != null && !busy)
            }
        }
    }
}

/** ChallengeWaitStart, ChallengeLive, ChallengeResult, ChallengeVoid를 도전 상태에 따라 보여줘요. */
@Composable
fun ChallengeDetailScreen(challenge: Challenge, myId: String, onBack: () -> Unit, onCheer: (Friend) -> Unit, onAgain: (Friend) -> Unit, onChanged: () -> Unit) {
    val me = challenge.me(myId)
    val other = challenge.others(myId).firstOrNull()
    val label = me?.appLabel ?: me?.app.orEmpty()
    if (challenge.kind == "group" && challenge.status != "void" && challenge.status != "canceled") {
        GroupView(challenge, myId, label, onBack, onChanged)
        return
    }
    when (challenge.status) {
        "finished" -> ResultView(challenge, myId, label, onBack, onAgain)
        "void", "canceled" -> VoidView(other?.nickname.orEmpty(), onBack)
        else -> LiveView(challenge, myId, label, onBack, onCheer, onChanged)
    }
}

@Composable
private fun LiveView(c: Challenge, myId: String, label: String, onBack: () -> Unit, onCheer: (Friend) -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    val me = c.me(myId)
    val other = c.others(myId).firstOrNull()
    var confirm by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var cheerTo by remember { mutableStateOf<Friend?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var requesting by remember { mutableStateOf(false) }
    var unlockRefresh by remember { mutableIntStateOf(0) }
    val mine = c.creatorId == myId
    var resend by remember { mutableStateOf<LinkShare?>(null) }
    resend?.let { ChallengeLinkShareScreen(it) { resend = null }; return }
    if (requesting) {
        UnlockRequestScreen(c, myId, onBack = { requesting = false }) { requesting = false; unlockRefresh++ }
        return
    }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.challenge_title, label, c.days))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                when (c.status) {
                    "sent" -> {
                        val name = other?.nickname
                        if (name.isNullOrBlank()) {
                            // 목록에 없는 친구에게 링크로 보낸 도전: 아직 받을 사람이 정해지지 않았어요
                            Text(stringResource(R.string.sent_waiting_link), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Gap(4)
                            Text(stringResource(R.string.sent_waiting_link_body), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                        } else {
                            Text(stringResource(R.string.sent_waiting, name), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    "waiting" -> {
                        Text(stringResource(R.string.wait_title, other?.nickname.orEmpty()), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.wait_body), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                    }
                    else -> {
                        val left = c.endsAt?.let { ((it - Clock.System.now()).inWholeHours + 23) / 24 }?.coerceAtLeast(0) ?: 0
                        Text(stringResource(R.string.live_left, left, criterionName(c.criterion)), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                        Gap(12)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.Gray50).padding(16.dp)) {
                            Score(stringResource(R.string.me), score(c, me), Modifier.weight(1f))
                            Score(other?.nickname.orEmpty(), score(c, other), Modifier.weight(1f))
                        }
                    }
                }
            }
            Gap(8)
            UiListRow(stringResource(R.string.period), value = rangeText(me?.firstDay, c.days))
            UiListRow(stringResource(R.string.create_criterion), value = criterionName(c.criterion))
            c.bet?.let { UiListRow(stringResource(R.string.bet), value = it) }
            val first = me?.firstDay
            if (c.status == "active" && me != null && first != null) {
                Text(stringResource(R.string.by_day), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
                val names = stringArrayResource(R.array.weekday_short)
                (0 until c.days).map { first.plus(DatePeriod(days = it)) }.forEach { d ->
                    val k = d.toString()
                    val a = me.days[k]
                    val b = other?.days?.get(k)
                    if (a != null || b != null) UiListRow(names[d.dayOfWeek.ordinal] + " " + d.day, value = stringResource(R.string.vs, a ?: 0, b ?: 0))
                }
            }
            if (c.status == "active") {
                Gap(12)
                UnlockCards(c, myId, unlockRefresh) { requesting = true }
            }
            error?.let { Text(challengeError(it), fontSize = 13.sp, color = MumchitColors.CriticalText, modifier = Modifier.padding(16.dp)) }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (other != null && c.status == "active") UiButton(stringResource(R.string.cheer_to, other.nickname), { cheerTo = Friend(other.userId, other.nickname) })
                notice?.let { Text(it, fontSize = 13.sp, color = MumchitColors.FgSecondary) }
                if (mine && c.viaLink && c.status == "sent") {
                    // ChallengeLinkSentSheet: 링크 다시 보내기, 링크 복사(공유 화면에 함께 있어요)
                    UiButton(stringResource(R.string.link_resend), {
                        scope.launch {
                            runCatching { app.mumchit.core.account.SocialRepository.get(context).createInvite(c.id).url }
                                .onSuccess { url -> resend = LinkShare(label, c.days, c.criterion, url, c.bet) }.onFailure { error = it }
                        }
                    })
                }
                if (mine && (c.status == "sent" || c.status == "waiting")) UiButton(stringResource(R.string.cancel_challenge), { confirm = "cancel" }, variant = ButtonVariant.WEAK)
                if (c.status == "active") UiButton(stringResource(R.string.forfeit), { confirm = "forfeit" }, variant = ButtonVariant.GHOST, large = false)
                if (c.status == "waiting") Text(stringResource(R.string.wait_cancel_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
            }
        }
    }
    cheerTo?.let { f -> CheerSheet(f, onDismiss = { cheerTo = null }) { msg -> cheerTo = null; notice = msg } }
    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(if (what == "cancel") R.string.cancel_q else R.string.forfeit_q)) },
            text = { Text(stringResource(if (what == "cancel") R.string.cancel_body else R.string.forfeit_body, other?.nickname.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch {
                        runCatching { if (what == "cancel") repo.cancel(c.id) else repo.forfeit(c.id) }
                            .onSuccess { onChanged() }.onFailure { error = it }
                    }
                }) { Text(stringResource(if (what == "cancel") R.string.cancel_challenge else R.string.forfeit), color = MumchitColors.CriticalText) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } },
            containerColor = MumchitColors.White,
        )
    }
}

/** 기준에 맞는 지금 값: 덜 연 사람은 연 횟수, 목표 지킨 날은 지킨 날 수 */
@Composable
private fun score(c: Challenge, m: app.mumchit.core.account.Member?): String {
    if (m == null) return "-"
    return if (c.criterion == "goal_days") stringResource(R.string.n_days_kept, m.days.values.count { it <= (m.goal ?: 0) })
    else stringResource(R.string.n_times, m.total)
}

@Composable
private fun Score(name: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ResultView(c: Challenge, myId: String, label: String, onBack: () -> Unit, onAgain: (Friend) -> Unit) {
    val me = c.me(myId)
    val other = c.others(myId).firstOrNull()
    val win = me?.rank == 1 && (other?.rank ?: 2) > 1
    val tie = me?.rank != null && me.rank == other?.rank
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.result_title, label, c.days))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(if (win || tie) Mood.CHEER2 else Mood.CALM, 140)
            Gap(12)
            val otherName = other?.nickname?.ifBlank { null } ?: stringResource(R.string.push_someone)
            Text(when {
                tie -> stringResource(R.string.result_tie)
                win -> stringResource(R.string.result_win)
                else -> stringResource(R.string.result_lose, otherName)
            }, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp),
                fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Gap(16)
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.Gray50).padding(16.dp)) {
                Score(stringResource(R.string.me), score(c, me), Modifier.weight(1f))
                Score(other?.nickname.orEmpty(), score(c, other), Modifier.weight(1f))
            }
            c.bet?.let { bet ->
                Gap(16)
                val loser = when { tie -> null; win -> other?.nickname; else -> null }
                Text(
                    when {
                        tie -> stringResource(R.string.result_bet_tie, bet)
                        loser != null -> stringResource(R.string.result_bet_they, loser, bet)
                        else -> stringResource(R.string.result_bet_me, bet)
                    },
                    fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            Gap(24)
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (other != null) UiButton(stringResource(if (win) R.string.again else R.string.rematch), { onAgain(Friend(other.userId, other.nickname)) })
                UiTextLink(stringResource(R.string.close), onBack, Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun VoidView(name: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(Mood.CALM, 140)
        Gap(16)
        Text(stringResource(R.string.void_title, name), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Gap(8)
        Text(stringResource(R.string.void_body), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
        Gap(24)
        UiButton(stringResource(R.string.ok), onBack)
    }
}

/** GroupWaiting, GroupLive, GroupResult: 여럿이 도전. 같은 값이면 같은 순위예요. */
@Composable
private fun GroupView(c: Challenge, myId: String, label: String, onBack: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<Throwable?>(null) }
    var cheerTo by remember { mutableStateOf<Friend?>(null) }
    var confirmForfeit by remember { mutableStateOf(false) }
    val active = c.members.filter { it.accept == "accepted" }
    val accepted = active.size
    // 지금 순위: 덜 연 사람 기준은 적을수록, 목표 지킨 날은 많을수록 위. 기권한 사람은 맨 뒤.
    fun value(m: app.mumchit.core.account.Member) =
        if (c.criterion == "goal_days") -m.days.values.count { it <= (m.goal ?: 0) } else m.total
    val ranked = if (c.status == "finished") active.sortedWith(compareBy({ it.rank ?: Int.MAX_VALUE }, { it.nickname }))
        else active.sortedWith(compareBy({ it.forfeited }, { value(it) }, { it.nickname }))
    val ranks = if (c.status == "finished") ranked.map { it.rank ?: 0 } else ranked.map { m ->
        if (m.forfeited) ranked.count { !it.forfeited } + 1 else 1 + ranked.count { !it.forfeited && value(it) < value(m) }
    }
    val myRank = ranked.indexOfFirst { it.userId == myId }.takeIf { it >= 0 }?.let { ranks[it] }

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(if (c.status == "finished") R.string.result_title else R.string.challenge_title, label, c.days))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                when (c.status) {
                    "sent" -> {
                        Text(stringResource(R.string.group_gathered, c.members.size, accepted), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.group_wait_note), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                    }
                    "waiting" -> Text(stringResource(R.string.group_waiting_start), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    "active" -> {
                        val left = c.endsAt?.let { ((it - Clock.System.now()).inWholeHours + 23) / 24 }?.coerceAtLeast(0) ?: 0
                        Text(stringResource(R.string.group_live_line, accepted, left, criterionName(c.criterion)), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                        myRank?.let { Gap(8); Text(stringResource(R.string.my_rank, it), fontSize = 24.sp, fontWeight = FontWeight.Bold) }
                    }
                    "finished" -> {
                        Mascot(Mood.CHEER2, 110)
                        Text(if (myRank == 1) stringResource(R.string.group_first) else stringResource(R.string.group_rank_result, myRank ?: 0),
                            fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Gap(12)
            if (c.status == "sent") {
                c.members.forEach { m ->
                    UiListRow(m.nickname, value = stringResource(when {
                        m.userId == c.creatorId -> R.string.member_creator
                        m.accept == "accepted" -> R.string.member_accepted
                        m.accept == "declined" -> R.string.member_declined
                        else -> R.string.member_pending
                    }))
                }
            } else {
                ranked.forEachIndexed { i, m ->
                    val today = m.days.maxByOrNull { it.key }?.value
                    UiListRow(
                        stringResource(R.string.rank_name, ranks[i], if (m.userId == myId) stringResource(R.string.me) else m.nickname),
                        detail = if (m.forfeited) stringResource(R.string.member_forfeited) else today?.let { stringResource(R.string.today_n, it) },
                        value = score(c, m),
                    )
                }
            }
            c.bet?.let { UiListRow(stringResource(R.string.bet), value = it) }
            error?.let { Text(challengeError(it), fontSize = 13.sp, color = MumchitColors.CriticalText, modifier = Modifier.padding(16.dp)) }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (c.status == "sent" && c.creatorId == myId) {
                    UiButton(stringResource(R.string.group_start_now, accepted), {
                        scope.launch { runCatching { repo.start(c.id) }.onSuccess { onChanged() }.onFailure { error = it } }
                    }, enabled = accepted >= 3)
                    UiButton(stringResource(R.string.cancel_challenge), {
                        scope.launch { runCatching { repo.cancel(c.id) }.onSuccess { onChanged() }.onFailure { error = it } }
                    }, variant = ButtonVariant.GHOST, large = false)
                }
                if (c.status == "active") {
                    UnlockCards(c, myId, 0) { }
                    val others = c.others(myId).filter { it.accept == "accepted" }
                    others.firstOrNull()?.let { UiButton(stringResource(R.string.cheer_send_group), { cheerTo = Friend(it.userId, it.nickname) }) }
                    UiButton(stringResource(R.string.forfeit), { confirmForfeit = true }, variant = ButtonVariant.GHOST, large = false)
                }
            }
        }
    }
    cheerTo?.let { f -> CheerSheet(f, onDismiss = { cheerTo = null }) { cheerTo = null } }
    if (confirmForfeit) {
        AlertDialog(
            onDismissRequest = { confirmForfeit = false },
            title = { Text(stringResource(R.string.forfeit_q)) },
            text = { Text(stringResource(R.string.group_forfeit_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmForfeit = false
                    scope.launch { runCatching { repo.forfeit(c.id) }.onSuccess { onChanged() }.onFailure { error = it } }
                }) { Text(stringResource(R.string.forfeit), color = MumchitColors.CriticalText) }
            },
            dismissButton = { TextButton(onClick = { confirmForfeit = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = MumchitColors.White,
        )
    }
}

/** ChallengeFriendPick, ChallengeFriendPickMany: 1명이면 1:1, 2명 이상이면 여럿이(나 포함 6명까지) */
@Composable
fun ChallengeFriendPickScreen(onBack: () -> Unit, onNext: (List<Friend>) -> Unit, onLink: () -> Unit) {
    val context = LocalContext.current
    val social = remember { app.mumchit.core.account.SocialRepository.get(context) }
    val gate = remember { app.mumchit.core.data.EntitlementRepository.get(context).gate() }
    var friends by remember { mutableStateOf<List<Friend>>(emptyList()) }
    var picked by remember { mutableStateOf(emptyList<Friend>()) }
    LaunchedEffect(Unit) { runCatching { social.friends() }.onSuccess { friends = it } }
    val groupAllowed = gate.check(app.mumchit.core.model.entitlement.Feature.GROUP_CHALLENGE_CREATE) ==
        app.mumchit.core.model.entitlement.GateResult.Allowed
    val maxOthers = 5
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.pick_title), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                Text(stringResource(R.string.pick_sub), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            }
            Gap(12)
            friends.forEach { f ->
                val on = picked.any { it.id == f.id }
                val canAdd = picked.isEmpty() || (groupAllowed && picked.size < maxOthers)
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    UiSelectCard(f.nickname, {
                        picked = if (on) picked.filter { it.id != f.id } else if (canAdd) picked + f else picked
                    }, on = on, mode = SelectMode.CHECK, disabled = !on && !canAdd)
                }
            }
            if (!groupAllowed) Text(stringResource(R.string.group_locked), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(16.dp))
            UiTextLink(stringResource(R.string.link_challenge), onLink, Modifier.padding(horizontal = 16.dp))
        }
        Box(Modifier.padding(16.dp)) {
            UiButton(
                when {
                    picked.size >= 2 -> stringResource(R.string.pick_next_group, picked.size + 1)
                    picked.size == 1 -> stringResource(R.string.pick_next_duel, Josa.gwaWa(picked.first().nickname))
                    else -> stringResource(R.string.pick_none)
                },
                { onNext(picked) }, enabled = picked.isNotEmpty(),
            )
        }
    }
}


/** 링크로 보낼 도전 카드에 들어갈 값 */
internal data class LinkShare(val appLabel: String, val days: Int, val criterion: String, val url: String, val bet: String? = null)

/**
 * ChallengeLinkShare: 친구가 받을 카드를 미리 보여주고 보내는 방법 세 가지(기능 명세 8.6).
 * 카카오톡이 없으면 다른 앱으로 공유로 넘겨요. 링크는 7일 동안 열 수 있어요.
 */
@Composable
internal fun ChallengeLinkShareScreen(share: LinkShare, onDone: () -> Unit) {
    val context = LocalContext.current
    val text = stringResource(R.string.link_share_text, share.appLabel, share.days) + " " + share.url
    val chooserTitle = stringResource(R.string.link_share_title)
    val copied = stringResource(R.string.link_copied)
    var notice by remember { mutableStateOf<String?>(null) }
    fun send(pkg: String?) {
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
        val ok = pkg != null && runCatching { context.startActivity(android.content.Intent(intent).setPackage(pkg).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (!ok) runCatching { context.startActivity(android.content.Intent.createChooser(intent, chooserTitle).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    val scope = rememberCoroutineScope()
    val nickname by remember { AccountRepository.get(context).nickname }.collectAsState(initial = null)
    val rule = stringResource(R.string.link_card_rule, criterionName(share.criterion))
    val card = KakaoCard(
        line1 = share.appLabel,
        line2 = stringResource(R.string.share_img_line2),
        title = nickname?.let { stringResource(R.string.share_kakao_title, it, share.appLabel, share.days) }
            ?: stringResource(R.string.link_card_title, share.appLabel, share.days),
        description = share.bet?.let { stringResource(R.string.share_kakao_desc_bet, rule, it) } ?: rule,
        button = stringResource(R.string.share_kakao_button),
        url = share.url,
    )
    var sending by remember { mutableStateOf(false) }
    // 링크를 만들자마자 카드 이미지를 그려 올려요. 메신저가 링크를 읽기 전에 올라가 있어야 미리보기에 나와요.
    val social = remember { app.mumchit.core.account.SocialRepository.get(context) }
    var cardUrl by remember(share.url) { mutableStateOf<String?>(null) }
    var cardReady by remember(share.url) { mutableStateOf(false) }
    LaunchedEffect(share.url) {
        val code = share.url.trimEnd('/').substringAfterLast('/')
        cardUrl = kotlinx.coroutines.withTimeoutOrNull(6_000) {
            runCatching {
                val jpeg = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { SharePreview.jpeg(context, card.line1, card.line2) }
                social.uploadInviteCard(code, jpeg)
            }.getOrNull()
        }
        cardReady = true
    }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onDone, title = stringResource(R.string.link_share_nav))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.link_share_head), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Gap(6)
            Text(stringResource(R.string.link_share_sub), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(20)
            // 친구가 받을 카드 미리 보기
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.SelectedBg).padding(20.dp)) {
                Text(stringResource(R.string.link_card_title, share.appLabel, share.days), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Gap(4)
                Text(stringResource(R.string.link_card_rule, criterionName(share.criterion)), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                Gap(12)
                Text(share.url, fontSize = 13.sp, color = MumchitColors.SkyText)
            }
            Gap(8)
            Text(stringResource(R.string.link_valid), fontSize = 13.sp, color = MumchitColors.FgSecondary)
            notice?.let { Gap(8); Text(it, fontSize = 13.sp, color = MumchitColors.FgSecondary) }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UiButton(stringResource(R.string.link_kakao), {
                if (sending) return@UiButton
                sending = true
                scope.launch {
                    // 공식 SDK로 미리보기 카드를 보내요. 안 되면 글과 링크만 카카오톡으로 넘겨요.
                    if (!shareToKakao(context, card, cardUrl)) send("com.kakao.talk")
                    sending = false
                }
            }, enabled = !sending && cardReady, loading = !cardReady || sending)
            UiButton(stringResource(R.string.link_copy), {
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("mumchit", text))
                notice = copied
            }, variant = ButtonVariant.WEAK)
            UiButton(stringResource(R.string.link_other), { send(null) }, variant = ButtonVariant.WEAK, enabled = cardReady)
            UiButton(stringResource(R.string.done), onDone, variant = ButtonVariant.GHOST, large = false)
        }
    }
}
