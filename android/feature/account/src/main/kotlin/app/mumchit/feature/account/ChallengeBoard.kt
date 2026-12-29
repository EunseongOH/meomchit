package app.mumchit.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.Member
import app.mumchit.core.account.Standing
import app.mumchit.core.account.byGoal
import app.mumchit.core.account.lead
import app.mumchit.core.account.points
import app.mumchit.core.account.standings
import app.mumchit.core.design.Cloud
import app.mumchit.core.design.Gap
import app.mumchit.core.design.GiftBox
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import app.mumchit.core.design.MyTint
import app.mumchit.core.design.PlayerAvatar
import app.mumchit.core.design.PlayerShimi
import app.mumchit.core.design.PlayerTint
import app.mumchit.core.design.PodiumBlock
import app.mumchit.core.design.ScenePill
import app.mumchit.core.design.SceneSky
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.floating
import app.mumchit.core.design.playerTints
import app.mumchit.core.design.rememberEntrance
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import kotlin.time.Clock

// 도전 화면의 하늘 장면과 점수판. 화면(ChallengeScreens, FriendsScreens)이 가져다 써요.

internal fun Challenge.tints(myId: String): Map<String, PlayerTint> = playerTints(members.map { it.userId }, myId)

internal fun Challenge.daysLeft(): Int = (endsAt?.let { ((it - Clock.System.now()).inWholeHours + 23) / 24 } ?: 0L).coerceIn(0, days.toLong()).toInt()

/** 겨루는 값을 글로: "5번", "3일" */
@Composable
internal fun score(c: Challenge, m: Member?): String =
    if (m == null) "-" else stringResource(if (c.byGoal) R.string.n_days_kept else R.string.n_times, c.points(m))

@Composable
internal fun winRule(c: Challenge) = stringResource(R.string.win_rule, criterionName(c.criterion))

/** 도전 결과 한마디: 이겼어요, 비겼어요, 졌어요, 2위 */
@Composable
internal fun resultLabel(c: Challenge, myId: String): String {
    val me = c.me(myId)
    val others = c.others(myId)
    return when {
        me?.rank == 1 && others.none { it.rank == 1 } -> stringResource(R.string.together_win)
        c.kind == "group" && me?.rank != null -> stringResource(R.string.together_rank, me.rank ?: 0)
        me?.rank != null && others.any { it.rank == me.rank } -> stringResource(R.string.together_tie)
        else -> stringResource(R.string.together_lose)
    }
}

/** 장면 안의 글자는 그림에 맞춘 자리에 있어서, 글자를 아주 크게 쓰는 휴대폰에서도 조금만 커져요. 같은 내용은 아래 목록에도 있어요. */
@Composable
private fun Stage(height: Dp, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.15f))) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.TopCenter, content = content)
    }
}

@Composable
private fun BackClouds() {
    Cloud(150.dp, Modifier.offset(x = (-180).dp, y = 84.dp).alpha(0.55f).floating(3))
    Cloud(130.dp, Modifier.offset(x = 176.dp, y = 6.dp).alpha(0.55f).floating(5))
}

/** 장면 위의 제목과 짧은 안내 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SceneHeader(title: String, sub: String? = null, big: Boolean = false, pills: List<String> = emptyList()) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = if (big) 30.sp else 26.sp, lineHeight = if (big) 38.sp else 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (!sub.isNullOrEmpty()) { Gap(4); Text(sub, fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center) }
        if (pills.isNotEmpty()) {
            Gap(10)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) { pills.forEach { ScenePill(it) } }
        }
    }
}

/** 둘이 겨루는 중. 앞선 사람의 구름이 더 높이 떠 있고 왕관을 써요. 시작 전에는 [scores]를 숨겨요. */
@Composable
internal fun DuelScene(c: Challenge, myId: String, scores: Boolean) {
    val me = c.me(myId) ?: return
    val other = c.others(myId).firstOrNull()
    val lead = if (scores && other != null) c.lead(me, other) else 0
    val tints = c.tints(myId)
    val entrance by rememberEntrance()

    @Composable
    fun BoxScope.Player(dx: Dp, m: Member?, tint: PlayerTint, name: String, ahead: Int, phase: Int) {
        val even = 176f
        val y = when { ahead > 0 -> 148f; ahead < 0 -> 204f; else -> even }
        Box(Modifier.offset(x = dx).width(156.dp).height(316.dp).graphicsLayer { translationY = (even + (y - even) * entrance).dp.toPx() - 146.dp.toPx() }.floating(phase)) {
            Cloud(156.dp, Modifier.offset(y = 146.dp))
            PlayerShimi(if (ahead > 0) Mood.CHEER2 else if (scores) Mood.CALM else Mood.CHEER, tint, 116.dp,
                Modifier.align(Alignment.TopCenter).offset(y = 24.dp), crown = ahead > 0, faded = m == null || m.accept == "pending")
            Column(
                Modifier.align(Alignment.TopCenter).offset(y = 192.dp).width(112.dp).shadow(6.dp, RoundedCornerShape(14.dp), ambientColor = Color(0x33005078), spotColor = Color(0x33005078))
                    .background(MumchitColors.White, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(name, fontSize = MumchitType.Caption1, fontWeight = FontWeight.Medium, color = MumchitColors.FgSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (scores) Text(score(c, m), fontSize = MumchitType.Title1, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
    Stage(316.dp) {
        BackClouds()
        Player((-92).dp, me, MyTint, stringResource(R.string.me), lead, 0)
        Player(92.dp, other, tints[other?.userId] ?: app.mumchit.core.design.playerTint("?"), other?.nickname?.ifBlank { null } ?: "?", -lead, 2)
    }
}

/** 시상대. 1등이 가운데(둘이면 왼쪽이 나), 같은 순위는 같은 높이예요. */
@Composable
internal fun PodiumScene(c: Challenge, myId: String) {
    val all = c.standings(myId)
    val duel = all.size <= 2
    val shown = if (duel) all.sortedBy { it.member.userId != myId } else listOfNotNull(all.getOrNull(1), all[0], all.getOrNull(2))
    // 아무도 앞서지 않았으면(첫날 모두 0번) 왕관을 씌우지 않아요. 비긴 결과는 둘 다 씌워요.
    val crowns = c.status == "finished" || all.any { it.rank != 1 }
    val tints = c.tints(myId)
    val entrance by rememberEntrance()
    Stage(if (duel) 336.dp else 322.dp) {
        BackClouds()
        shown.forEachIndexed { i, s ->
            val first = s.rank == 1
            val w = if (duel) (if (first) 146f else 130f) else if (first) 116f else 108f
            val h = if (duel) (if (first) 180f else 136f) else listOf(192f, 154f, 128f)[(s.rank - 1).coerceIn(0, 2)]
            val stage = if (duel) 336f else 322f
            val dx = if (duel) (if (i == 0) -76 else 76) else (i - 1) * 113
            val figure = w * 0.96f
            Box(Modifier.offset(x = dx.dp).width(w.dp).height((stage + 24).dp).graphicsLayer { translationY = (1f - entrance) * h.dp.toPx() }) {
                // 살짝 튀어 올라도 아래가 비지 않게 24만큼 더 길어요.
                PodiumBlock(s.rank, w.dp, (h + 24).dp, Modifier.align(Alignment.BottomCenter)) {
                    Text(name(s.member, myId), fontSize = MumchitType.Caption1, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(score(c, s.member), fontSize = MumchitType.Title2, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                PlayerShimi(if (first && crowns) Mood.CHEER2 else if (c.status == "finished") Mood.CHEER else Mood.CALM, tints.getValue(s.member.userId), figure.dp,
                    Modifier.align(Alignment.TopCenter).offset(y = (stage - h + w * 0.16f - figure * 1.27f).dp), crown = first && crowns, faded = s.member.forfeited)
            }
        }
    }
}

@Composable
private fun name(m: Member, myId: String) = if (m.userId == myId) stringResource(R.string.me) else m.nickname

/** 날마다 연 횟수. 그날 이긴 칸(목표로 겨루면 지킨 칸)을 그 사람의 색으로 칠해요. */
@Composable
internal fun DayBoard(c: Challenge, myId: String, modifier: Modifier = Modifier) {
    val me = c.me(myId) ?: return
    val other = c.others(myId).firstOrNull() ?: return
    val first = me.firstDay ?: return
    val tint = c.tints(myId)[other.userId] ?: return
    val weekdays = stringArrayResource(R.array.weekday_short)
    val dates = (0 until c.days).map { first.plus(DatePeriod(days = it)) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            Text(stringResource(R.string.by_day), fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold)
            Text(stringResource(if (c.byGoal) R.string.by_day_hint_goal else R.string.by_day_hint), fontSize = MumchitType.Caption1, color = MumchitColors.FgTertiary)
        }
        dates.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.width(48.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Spacer(Modifier.height(18.dp))
                    listOf(stringResource(R.string.me), other.nickname).forEach {
                        Box(Modifier.height(34.dp), contentAlignment = Alignment.CenterStart) {
                            Text(it, fontSize = MumchitType.Caption1, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                week.forEach { d ->
                    val key = d.toString()
                    val a = me.days[key]
                    val b = other.days[key]
                    val known = a != null || b != null
                    val label = weekdays[d.dayOfWeek.ordinal]
                    val spoken = if (known) label + " " + d.day + ", " + stringResource(R.string.vs, a ?: 0, b ?: 0) else label + " " + d.day
                    Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = MumchitType.Caption2, color = MumchitColors.FgTertiary, maxLines = 1) }
                        DayCell(if (known) a ?: 0 else null, known && dayWon(c, me, a ?: 0, b ?: 0), MyTint.strong)
                        DayCell(if (known) b ?: 0 else null, known && dayWon(c, other, b ?: 0, a ?: 0), tint.strong)
                    }
                }
                // 3일 도전도 칸 크기가 같게 빈자리를 채워요.
                if (week.size < 7) Spacer(Modifier.weight((7 - week.size).toFloat()))
            }
        }
    }
}

private fun dayWon(c: Challenge, m: Member, mine: Int, theirs: Int) = if (c.byGoal) mine <= (m.goal ?: 0) else mine < theirs

@Composable
private fun DayCell(value: Int?, won: Boolean, color: Color) {
    val shape = RoundedCornerShape(10.dp)
    val look = if (value == null) Modifier.border(1.dp, MumchitColors.Line, shape) else Modifier.background(if (won) color else MumchitColors.Gray100, shape)
    Box(Modifier.fillMaxWidth().height(34.dp).then(look), contentAlignment = Alignment.Center) {
        if (value != null) Text("$value", fontSize = MumchitType.Body2, fontWeight = FontWeight.SemiBold, color = if (won) MumchitColors.Fg else MumchitColors.FgTertiary, maxLines = 1)
    }
}

/** 내기. 무엇을 걸었는지, 끝난 뒤에는 누가 하기로 했는지 */
@Composable
internal fun BetCard(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.SelectedBg).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GiftBox(44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.bet), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
            Text(text, fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold)
        }
    }
}

/** 여럿이 도전의 순위 한 줄 */
@Composable
internal fun RankRow(c: Challenge, s: Standing, myId: String, tint: PlayerTint) {
    val m = s.member
    val mine = m.userId == myId
    val today = m.days.maxByOrNull { it.key }?.value
    val detail = when {
        m.forfeited -> stringResource(R.string.member_forfeited)
        c.status == "active" -> today?.let { stringResource(R.string.today_n, it) }
        else -> null
    }
    val rankLabel = stringResource(R.string.together_rank, s.rank)
    Row(
        Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (mine) MumchitColors.SelectedBg else MumchitColors.White)
            .semantics(mergeDescendants = true) {}.padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${s.rank}", Modifier.width(28.dp).clearAndSetSemantics { contentDescription = rankLabel }, fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            color = if (s.rank == 1) MumchitColors.Fg else MumchitColors.FgTertiary)
        Spacer(Modifier.width(8.dp))
        PlayerAvatar(tint, 40.dp, if (m.forfeited) Mood.CALM else Mood.CHEER)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name(m, myId), fontSize = MumchitType.Body1, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, fontSize = MumchitType.Caption1, color = MumchitColors.FgTertiary)
        }
        Text(score(c, m), Modifier.padding(start = 12.dp), fontSize = MumchitType.Title3, fontWeight = FontWeight.Bold)
    }
}

/** 같이 탭의 진행 중 도전 카드. 열지 않아도 누가 앞서는지 보여요. */
@Composable
fun ChallengeCard(c: Challenge, myId: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val me = c.me(myId)
    val other = c.others(myId).firstOrNull()
    val started = c.status == "active"
    val tints = c.tints(myId)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(SceneSky.DAY.top, Color(0xFFDDF6FF))))
            .clickable(role = Role.Button, onClick = onClick).padding(top = 14.dp, bottom = 14.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.challenge_title, me?.appLabel ?: c.creator?.appLabel.orEmpty(), c.days), Modifier.weight(1f), fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (started) { Spacer(Modifier.width(8.dp)); ScenePill(stringResource(R.string.days_left, c.daysLeft())) }
        }
        if (c.kind == "group" || other == null || me == null) GroupCardBody(c, myId, tints) else {
            val lead = if (started) c.lead(me, other) else 0
            Stage(136.dp) {
                CardPlayer((-112).dp, MyTint, stringResource(R.string.me), lead)
                CardPlayer(112.dp, tints.getValue(other.userId), other.nickname, -lead)
                Column(Modifier.width(120.dp).offset(y = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (started) "${c.points(me)} : ${c.points(other)}" else "VS", fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(if (started) winRule(c) else stringResource(R.string.home_ch_waiting), fontSize = MumchitType.Caption2, lineHeight = 16.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                }
            }
        }
        if (started) {
            Gap(12)
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val gone = c.days - c.daysLeft() + 1
                repeat(c.days) { i -> Box(Modifier.weight(1f).height(5.dp).background(if (i < gone) MumchitColors.Control else MumchitColors.White, CircleShape)) }
            }
        }
    }
}

@Composable
private fun CardPlayer(dx: Dp, tint: PlayerTint, name: String, ahead: Int) {
    val y = if (ahead > 0) 0.dp else if (ahead < 0) 22.dp else 12.dp
    Box(Modifier.offset(x = dx, y = y).size(116.dp, 114.dp)) {
        Cloud(116.dp, Modifier.offset(y = 70.dp))
        PlayerShimi(if (ahead < 0) Mood.CALM else Mood.CHEER2, tint, 68.dp, Modifier.align(Alignment.TopCenter), crown = ahead > 0)
        Text(name, Modifier.align(Alignment.TopCenter).offset(y = 90.dp).width(92.dp), fontSize = MumchitType.Caption1, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GroupCardBody(c: Challenge, myId: String, tints: Map<String, PlayerTint>) {
    val line = c.standings(myId)
    val started = c.status == "active"
    val crowns = started && line.any { it.rank != 1 }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            line.forEach { s -> PlayerAvatar(tints.getValue(s.member.userId), 44.dp, crown = crowns && s.rank == 1, modifier = Modifier.border(2.dp, MumchitColors.White, CircleShape)) }
        }
        val mine = line.firstOrNull { it.member.userId == myId }
        if (started && mine != null) Text(stringResource(R.string.together_rank, mine.rank), Modifier.padding(start = 8.dp), fontSize = 28.sp, fontWeight = FontWeight.Bold)
    }
    Text(if (started) stringResource(R.string.together_group_n, line.size) + ", " + winRule(c) else stringResource(R.string.home_ch_waiting),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
}

/** 모으는 중. 들어온 사람은 구름 위에 서고, 아직 답하지 않은 사람은 흐려요. 빈 구름을 누르면 더 불러요. */
@Composable
internal fun LobbyScene(c: Challenge, myId: String, onAdd: (() -> Unit)? = null) {
    val tints = c.tints(myId)
    val people = c.members.filter { it.accept != "declined" }.sortedBy { it.userId != myId }
    val slots: List<Member?> = people.take(6) + (if (onAdd != null && people.size < 6) listOf(null) else emptyList())
    val rows = if (slots.size <= 3) listOf(slots) else slots.chunked((slots.size + 1) / 2)
    val more = stringResource(R.string.gather_more)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                row.forEach { m ->
                    Column(Modifier.weight(1f, fill = false).width(114.dp).then(
                        if (m == null && onAdd != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = more, onClick = onAdd).semantics { contentDescription = more } else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(108.dp, 128.dp), contentAlignment = Alignment.TopCenter) {
                            Cloud(108.dp, Modifier.offset(y = 86.dp).alpha(if (m == null) 0.6f else 1f))
                            if (m != null) PlayerShimi(if (m.accept == "accepted") Mood.CHEER else Mood.CALM, tints.getValue(m.userId), 82.dp, faded = m.accept != "accepted")
                            else Box(Modifier.offset(y = 42.dp).size(44.dp).background(MumchitColors.White, CircleShape), contentAlignment = Alignment.Center) { UiIcon(MIcon.Plus, MumchitColors.SkyCardText) }
                        }
                        Text(if (m == null) stringResource(R.string.room_invite) else name(m, myId).ifBlank { "?" }, fontSize = MumchitType.Caption1, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (m == null) MumchitColors.SkyCardText else MumchitColors.Fg)
                    }
                }
            }
        }
    }
}

/** 처음 보는 사람에게 같이 줄이기가 무엇인지 보여주는 장면. 누가 덜 여는지 겨루는 모습이에요. */
@Composable
internal fun WelcomeScene(modifier: Modifier = Modifier) {
    val tints = playerTints(listOf("a", "b"), "")
    Stage(214.dp, modifier.clearAndSetSemantics { }) {
        BackClouds()
        Box(Modifier.offset(x = (-108).dp, y = 72.dp).size(120.dp, 140.dp).floating(2)) {
            Cloud(120.dp, Modifier.offset(y = 90.dp))
            PlayerShimi(Mood.CHEER, tints.getValue("a"), 84.dp, Modifier.align(Alignment.TopCenter))
        }
        Box(Modifier.offset(x = 108.dp, y = 60.dp).size(120.dp, 140.dp).floating(4)) {
            Cloud(120.dp, Modifier.offset(y = 90.dp))
            PlayerShimi(Mood.CHEER, tints.getValue("b"), 84.dp, Modifier.align(Alignment.TopCenter))
        }
        Box(Modifier.size(150.dp, 200.dp).floating(0)) {
            Cloud(150.dp, Modifier.offset(y = 126.dp))
            PlayerShimi(Mood.CHEER2, MyTint, 116.dp, Modifier.align(Alignment.TopCenter), crown = true)
        }
    }
}
