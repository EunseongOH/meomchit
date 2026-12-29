package app.mumchit.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.account.standings
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import app.mumchit.core.design.MyTint
import app.mumchit.core.design.PlayerAvatar
import app.mumchit.core.design.UiIcon
import io.github.jan.supabase.auth.status.SessionStatus

/**
 * 홈의 도전 카드(MainSolo, MainGroup). 로그인했고 진행 중이거나 시작을 기다리는 도전이 있을 때만 보여요.
 * 누르면 친구 탭으로 가요. 서버를 못 부르면 그리지 않아요(홈의 다른 기능은 그대로).
 */
@Composable
fun HomeChallengeCard(onOpen: () -> Unit) {
    val context = LocalContext.current
    val status by remember { AccountRepository.get(context).sessionStatus }.collectAsState()
    if (status !is SessionStatus.Authenticated) return
    val repo = remember { ChallengeRepository.get(context) }
    val live by produceState<Pair<List<Challenge>, String>?>(null) {
        value = runCatching {
            val me = repo.myId().orEmpty()
            repo.list().filter { it.status == "active" || it.status == "waiting" }.sortedBy { it.status != "active" } to me
        }.getOrNull()
    }
    val (all, me) = live ?: return
    val c = all.firstOrNull() ?: return
    val mine = c.me(me)
    val others = c.others(me)
    val app = mine?.appLabel ?: c.members.firstOrNull { it.userId == c.creatorId }?.appLabel.orEmpty()
    val title = when {
        c.kind == "group" -> stringResource(R.string.home_ch_group, others.size + 1, app)
        else -> stringResource(R.string.home_ch_duel, others.firstOrNull()?.nickname.orEmpty(), app)
    }
    val line = when {
        c.status == "waiting" -> stringResource(R.string.home_ch_waiting)
        c.kind == "group" -> {
            val ranked = c.standings(me)
            stringResource(R.string.home_ch_rank, ranked.size, ranked.firstOrNull { it.member.userId == me }?.rank ?: ranked.size)
        }
        else -> stringResource(R.string.home_ch_vs, mine?.total ?: 0, others.firstOrNull()?.nickname.orEmpty(), others.firstOrNull()?.total ?: 0)
    }
    Gap(12)
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.White)
            .clickable(onClick = onOpen).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tints = c.tints(me)
        val ahead = if (c.status != "active") emptyList() else c.standings(me).let { l -> if (l.all { it.rank == 1 }) emptyList() else l.filter { it.rank == 1 }.map { it.member.userId } }
        Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
            // 여럿이면 앞선 사람과 나만 보여줘요.
            (listOf(me) + (others.firstOrNull { it.userId in ahead } ?: others.firstOrNull())?.userId.let { listOfNotNull(it) }).forEach { id ->
                PlayerAvatar(tints[id] ?: MyTint, 40.dp, crown = id in ahead)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (all.size == 1) stringResource(R.string.home_ch_label) else stringResource(R.string.home_ch_label_many, all.size), fontSize = MumchitType.Caption1, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
            Gap(2)
            Text(title, fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(line, fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary, maxLines = 1)
        }
        UiIcon(MIcon.ChevronRight, MumchitColors.FgTertiary, size = 20.dp)
    }
}
