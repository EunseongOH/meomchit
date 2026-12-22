package app.mumchit.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiSectionLabel
import io.github.jan.supabase.auth.status.SessionStatus

private sealed interface TogetherState {
    data object Loading : TogetherState
    data object Offline : TogetherState
    data class Loaded(val list: List<Challenge>, val myId: String) : TogetherState
}

/**
 * RecordsTogether, RecordsTogetherEmpty: 기록 탭의 "같이". 친구와 한 도전을 진행 중, 끝난 순서로 모아요.
 * 로그인 전이거나 도전이 없으면 친구 탭으로 가는 안내를 보여줘요.
 */
@Composable
fun RecordsTogether(onFriends: () -> Unit) {
    val context = LocalContext.current
    val account = remember { AccountRepository.get(context) }
    val status by account.sessionStatus.collectAsState()
    val loggedIn = status is SessionStatus.Authenticated
    val state by produceState<TogetherState>(TogetherState.Loading, loggedIn) {
        value = if (!loggedIn) TogetherState.Loaded(emptyList(), "") else runCatching {
            val repo = ChallengeRepository.get(context)
            TogetherState.Loaded(repo.list().filter { it.status in setOf("waiting", "active", "finished") }, repo.myId().orEmpty())
        }.getOrDefault(TogetherState.Offline)
    }
    when (val s = state) {
        TogetherState.Loading -> Column(Modifier.fillMaxSize()) {}
        TogetherState.Offline -> Empty(stringResource(R.string.together_offline), null, onFriends)
        is TogetherState.Loaded -> if (s.list.isEmpty()) {
            Empty(stringResource(R.string.together_empty_title), stringResource(R.string.together_empty_body), onFriends)
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                val live = s.list.filter { it.status != "finished" }
                val ended = s.list.filter { it.status == "finished" }
                val wins = ended.count { it.me(s.myId)?.rank == 1 }
                Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile(stringResource(R.string.together_done), stringResource(R.string.n_count, ended.size), Modifier.weight(1f))
                    Tile(stringResource(R.string.together_wins), stringResource(R.string.n_count, wins), Modifier.weight(1f))
                    Tile(stringResource(R.string.together_live), stringResource(R.string.n_count, live.size), Modifier.weight(1f))
                }
                if (live.isNotEmpty()) {
                    UiSectionLabel(stringResource(R.string.sec_live))
                    live.forEach { ChallengeLine(it, s.myId, onFriends) }
                }
                if (ended.isNotEmpty()) {
                    UiSectionLabel(stringResource(R.string.sec_ended))
                    ended.forEach { ChallengeLine(it, s.myId, onFriends) }
                }
                Gap(24)
            }
        }
    }
}

@Composable
private fun ChallengeLine(c: Challenge, myId: String, onOpen: () -> Unit) {
    val me = c.me(myId)
    val others = c.others(myId)
    val who = if (c.kind == "group") stringResource(R.string.together_group_n, others.size + 1) else others.firstOrNull()?.nickname.orEmpty()
    val app = me?.appLabel ?: c.members.firstOrNull { it.userId == c.creatorId }?.appLabel.orEmpty()
    val result = when {
        c.status != "finished" -> stringResource(R.string.together_in_progress)
        me?.rank == 1 && others.none { it.rank == 1 } -> stringResource(R.string.together_win)
        me?.rank != null && others.any { it.rank == me.rank } && c.kind != "group" -> stringResource(R.string.together_tie)
        c.kind == "group" && me?.rank != null -> stringResource(R.string.together_rank, me.rank ?: 0)
        else -> stringResource(R.string.together_lose)
    }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.together_line_title, app, c.days), fontSize = MumchitType.Body1, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(who, fontSize = MumchitType.Caption1, color = MumchitColors.FgTertiary, maxLines = 1)
        }
        Text(result, fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold,
            color = if (c.status == "finished" && me?.rank == 1) MumchitColors.SkyText else MumchitColors.FgSecondary)
        Spacer(Modifier.width(4.dp))
        UiIcon(MIcon.ChevronRight, MumchitColors.FgTertiary, size = 20.dp)
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(MumchitColors.Gray50).padding(vertical = 14.dp, horizontal = 12.dp)) {
        Text(label, fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
        Gap(2)
        Text(value, fontSize = MumchitType.Title3, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Empty(title: String, body: String?, onFriends: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(Mood.CALM, 120)
        Gap(16)
        Text(title, fontSize = MumchitType.Title3, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        body?.let { Gap(6); Text(it, fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center) }
        Gap(20)
        UiButton(stringResource(R.string.together_go_friends), onFriends, large = false)
    }
}
