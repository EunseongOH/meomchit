package app.mumchit.feature.account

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.account.Friend
import app.mumchit.core.account.Presets
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiStepper
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.DayRule
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** 하루 목표 범위(목표 지킨 날 기준) */
internal const val GOAL_MIN = 0
internal const val GOAL_MAX = 30
internal const val GOAL_DEFAULT = 5
private const val BET_MAX = 30

private val CHALLENGE_DAYS = listOf(3, 7, 14)

internal fun criterionRes(c: String) = when (c) {
    "goal_days" -> R.string.crit_goal
    "most_reduced" -> R.string.crit_reduced
    else -> R.string.crit_fewer
}

@Composable
internal fun criterionName(c: String) = stringResource(criterionRes(c))

@Composable
internal fun challengeError(e: Throwable): String = when ((e as? ApiException)?.code) {
    "TOO_MANY_CHALLENGES" -> stringResource(R.string.err_too_many)
    "CHALLENGE_EXPIRED", "ALREADY_STARTED", "REQUEST_CLOSED" -> stringResource(R.string.err_closed)
    "PRESET_ONLY" -> stringResource(R.string.err_preset_only)
    "GOAL_REQUIRED" -> stringResource(R.string.err_goal)
    "GROUP_FULL" -> stringResource(R.string.err_full)
    "APP_MUST_MATCH" -> stringResource(R.string.err_same_app)
    "NOT_ENOUGH_MEMBERS" -> stringResource(R.string.err_not_enough)
    "FRIEND_REQUIRED" -> stringResource(R.string.err_not_connected)
    "FEATURE_LOCKED" -> stringResource(R.string.err_locked)
    else -> stringResource(R.string.offline)
}

/** 날짜 범위 "12월 20일 (일)부터 26일 (토)까지". 한국어와 일본어는 같은 달이면 뒤에는 날만 써요. */
@Composable
internal fun rangeText(first: LocalDate?, days: Int): String {
    if (first == null) return stringResource(R.string.range_after_accept, days)
    val last = first.plus(DatePeriod(days = days - 1))
    val context = LocalContext.current
    val short = first.month == last.month && AppLanguage.of(context) != AppLanguage.ENGLISH
    return stringResource(R.string.range, AppLanguage.date(context, "MMMEd", first), AppLanguage.date(context, if (short) "Ed" else "MMMEd", last))
}

/** 홈과 기록에 쓰는 내 하루 */
@Composable
private fun myDayRule(): DayRule {
    val context = LocalContext.current
    val settings by remember { SettingsStore(context).settings }.collectAsState(initial = Settings())
    return DayRule(TimeZone.of(settings.zoneId), settings.dayStartMin)
}

/** 하루가 바뀌는 시각을 이 휴대폰의 시각으로 보여줘요. */
@Composable
private fun startText(at: Instant): String {
    val local = at.toLocalDateTime(TimeZone.currentSystemDefault())
    return if (local.hour == 0 && local.minute == 0) stringResource(R.string.ch_midnight) else AppLanguage.time(LocalContext.current, at.toEpochMilliseconds())
}

/** 도전의 하루 시작 시간. 내 설정과 다르면 이 도전만 다르다고 알려줘요. [at]은 도전에서 다음 하루가 시작되는 시각이에요. */
@Composable
internal fun DayStartRow(at: Instant?) {
    if (at == null) return
    val zone = TimeZone.currentSystemDefault()
    val same = at.toLocalDateTime(zone).time == myDayRule().nextStart(Clock.System.now()).toLocalDateTime(zone).time
    UiListRow(stringResource(R.string.ch_day_start), stringResource(if (same) R.string.ch_day_start_same else R.string.ch_day_start_differs), value = startText(at))
}

@Composable
private fun DayStartRow(c: Challenge) = DayStartRow(c.dayRule?.nextStart(Clock.System.now()))

/**
 * ChallengeCreate: 같이 줄이기. 누구와 할지는 묻지 않고 먼저 만들어요. 다음 화면(ChallengeRoom)에서 사람을 모아요.
 * 연결된 사람 옆 "같이 줄이기"로 들어오면(friend) 만들자마자 그 사람에게 보내요.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChallengeCreateScreen(friend: Friend?, onBack: () -> Unit, onCreated: (String) -> Unit) {
    TrackScreen("ChallengeCreate")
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
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val myDay = myDayRule()
    LaunchedEffect(apps) { if (app == null) app = apps.firstOrNull { it.enabled } }
    val chipColors = FilterChipDefaults.filterChipColors(selectedContainerColor = MumchitColors.SelectedBg)

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.create_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (friend != null) {
                    Text(stringResource(R.string.create_to, friend.nickname), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Gap(6)
                    Text(stringResource(R.string.create_more_later), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                    Gap(20)
                }
                Label(stringResource(R.string.create_app))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    apps.filter { it.enabled }.forEach { a ->
                        FilterChip(selected = app?.pkg == a.pkg, onClick = { app = a }, label = { Text(a.label) }, colors = chipColors)
                    }
                }
                Text(stringResource(R.string.create_app_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                Gap(16)
                Label(stringResource(R.string.create_days))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CHALLENGE_DAYS.forEach { d ->
                        FilterChip(selected = days == d, onClick = { days = d }, label = { Text(stringResource(R.string.n_days, d)) }, colors = chipColors)
                    }
                }
                Text(stringResource(R.string.create_day_start, startText(myDay.nextStart(Clock.System.now()))), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                Gap(16)
                Label(stringResource(R.string.create_criterion))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiSelectCard(stringResource(R.string.crit_fewer), { criterion = "fewer_opens" }, detail = stringResource(R.string.crit_fewer_detail), on = criterion == "fewer_opens")
                    UiSelectCard(stringResource(R.string.crit_goal), { criterion = "goal_days" }, detail = stringResource(R.string.crit_goal_detail), on = criterion == "goal_days")
                }
                if (criterion == "goal_days") {
                    Gap(8)
                    UiStepper(stringResource(R.string.daily_goal), goal, { goal = it }, GOAL_MIN, GOAL_MAX)
                }
                Gap(16)
                Label(stringResource(R.string.create_bet))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Presets.BET.all(context).forEach { b ->
                        FilterChip(selected = bet == b, onClick = { bet = if (bet == b) "" else b }, label = { Text(b) }, colors = chipColors)
                    }
                }
                // 일본판은 준비된 내기만 골라요.
                if (!AppLanguage.isJapanese(context)) OutlinedTextField(bet, { if (it.length <= BET_MAX) bet = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(stringResource(R.string.bet_placeholder)) })
                Gap(8)
                Text(stringResource(R.string.bet_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                Gap(8)
                UiCallout(stringResource(R.string.fair_title), stringResource(R.string.fair_body))
                error?.let { Gap(8); Text(challengeError(it), fontSize = 13.sp, color = MumchitColors.CriticalText) }
                Gap(16)
            }
        }
        Box(Modifier.padding(16.dp)) {
            UiButton(friend?.let { stringResource(R.string.create_send, it.nickname) } ?: stringResource(R.string.next), {
                val a = app ?: return@UiButton
                busy = true; error = null
                scope.launch {
                    runCatching {
                        val id = repo.open(a.pkg, a.label, days, criterion, if (criterion == "goal_days") goal else null, bet.trim().ifEmpty { null })
                        // 초대를 못 보냈으면 만든 도전도 거둬서, 다시 눌렀을 때 같은 앱 도전이 두 개가 되지 않게 해요.
                        if (friend != null) runCatching { repo.invite(id, friend.id) }.onFailure { runCatching { repo.cancel(id) }; throw it }
                        id
                    }.onSuccess(onCreated).onFailure { error = it }
                    busy = false
                }
            }, enabled = app != null && !busy, loading = busy)
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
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
    TrackScreen(if (c.status == "waiting") "ChallengeWaitStart" else "ChallengeLive")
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
    if (requesting) {
        UnlockForAppScreen(me?.app.orEmpty(), onBack = { requesting = false }, onSent = { requesting = false; unlockRefresh++ })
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
                        Text(c.startsAt?.let { stringResource(R.string.wait_body, AppLanguage.dateTime(context, it.toEpochMilliseconds())) }.orEmpty(), fontSize = 14.sp, color = MumchitColors.FgSecondary)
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
            if (c.status != "finished") DayStartRow(c)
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
                if (mine && c.viaLink && c.status == "sent") ShareActions(stringResource(R.string.link_kakao), { challengeShare(context, c, c.me(myId)) }, { error = it }, what = "challenge")
                if (mine && (c.status == "sent" || c.status == "waiting")) UiButton(stringResource(R.string.cancel_challenge), { confirm = "cancel" }, variant = ButtonVariant.GHOST, large = false)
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
    TrackScreen("ChallengeResult")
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
    TrackScreen("ChallengeVoid")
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
    TrackScreen(if (c.status == "finished") "GroupResult" else "GroupLive")
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<Throwable?>(null) }
    var cheerTo by remember { mutableStateOf<Friend?>(null) }
    var confirmForfeit by remember { mutableStateOf(false) }
    var requesting by remember { mutableStateOf(false) }
    var unlockRefresh by remember { mutableIntStateOf(0) }
    if (requesting) {
        UnlockForAppScreen(c.me(myId)?.app.orEmpty(), onBack = { requesting = false }, onSent = { requesting = false; unlockRefresh++ })
        return
    }
    // 링크로 들어온 사람끼리는 연결되어 있지 않을 수 있어요. 응원은 연결된 사람에게만 보내요.
    var connected by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(Unit) { runCatching { app.mumchit.core.account.SocialRepository.get(context).friends() }.onSuccess { l -> connected = l.map { it.id }.toSet() } }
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
                    "waiting" -> {
                        Text(stringResource(R.string.group_waiting_start), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        c.startsAt?.let { Text(stringResource(R.string.wait_body, AppLanguage.dateTime(context, it.toEpochMilliseconds())), fontSize = 14.sp, color = MumchitColors.FgSecondary) }
                    }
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
            if (c.status != "finished") DayStartRow(c)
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
                    UnlockCards(c, myId, unlockRefresh) { requesting = true }
                    val others = c.others(myId).filter { it.accept == "accepted" && it.userId in connected }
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
