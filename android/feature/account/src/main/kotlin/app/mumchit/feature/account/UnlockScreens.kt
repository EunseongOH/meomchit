package app.mumchit.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.account.UnlockRequest
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiTopNav
import kotlinx.coroutines.launch

private const val REASON_MAX = 40
private val DURATIONS = listOf("1h" to R.string.dur_1h, "today" to R.string.dur_today, "until_end" to R.string.dur_end)

/** UnlockRequest: 도전 앱 제한 해제 허락 요청. 같은 앱을 줄이는 도전이 여럿이면 모두에게 한 번에 보내요. */
@Composable
private fun UnlockRequestScreen(challenges: List<Challenge>, myId: String, onBack: () -> Unit, onSent: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    val me = challenges.first().me(myId)
    var duration by remember { mutableStateOf("1h") }
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val pending = stringResource(R.string.err_request_pending)
    val cooldown = stringResource(R.string.err_request_cooldown)
    val noReason = stringResource(R.string.err_unlock_reason)
    val offline = stringResource(R.string.offline)
    val label = me?.appLabel ?: me?.app.orEmpty()
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.unlock_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.unlock_head, label), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (challenges.size == 1) {
                    val others = voters(challenges.first(), myId)
                    Text(
                        if (others.size <= 1) stringResource(R.string.unlock_who_one, others.firstOrNull()?.nickname.orEmpty())
                        else stringResource(R.string.unlock_who_many, others.size, others.size / 2 + 1),
                        fontSize = 14.sp, color = MumchitColors.FgSecondary,
                    )
                } else {
                    Text(stringResource(R.string.unlock_who_all, challenges.size), fontSize = 14.sp, lineHeight = 21.sp, color = MumchitColors.FgSecondary)
                    challenges.forEach { c ->
                        val others = voters(c, myId)
                        Card {
                            Text(others.map { stringResource(R.string.name_nim, it.nickname) }.let { AppLanguage.join(context, it) }, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            if (others.size > 1) Text(stringResource(R.string.unlock_need_n, others.size, others.size / 2 + 1), fontSize = 13.sp, color = MumchitColors.FgSecondary)
                        }
                    }
                }
                Gap(8)
                DURATIONS.forEach { (key, res) -> UiSelectCard(stringResource(res), { duration = key }, on = duration == key, mode = SelectMode.RADIO) }
                // 일본판은 이유를 글로 보내지 않아요.
                if (!AppLanguage.isJapanese(context)) OutlinedTextField(reason, { if (it.length <= REASON_MAX) reason = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(stringResource(R.string.unlock_reason, REASON_MAX)) })
                UiCallout(null, stringResource(R.string.unlock_counts))
                error?.let { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
            }
        }
        Box(Modifier.padding(16.dp)) {
            UiButton(stringResource(R.string.unlock_send), {
                val app = me?.app ?: return@UiButton
                busy = true; error = null
                scope.launch {
                    try {
                        repo.requestUnlock(challenges.first().id, app, duration, reason.trim().ifEmpty { null }); onSent()
                    } catch (e: ApiException) {
                        error = when (e.code) { "REQUEST_PENDING" -> pending; "REQUEST_COOLDOWN" -> cooldown; "PRESET_ONLY" -> noReason; else -> offline }
                    } catch (_: Exception) {
                        error = offline
                    } finally {
                        busy = false
                    }
                }
            }, enabled = !busy)
        }
    }
}

/** 해제 요청에 답할 사람. 서버도 이 사람들로 과반을 세요. */
private fun voters(c: Challenge, myId: String) = c.others(myId).filter { it.accept == "accepted" && !it.forfeited }

/** 진행 중 화면 안의 허락 요청 카드: 내가 기다리는 요청(UnlockWaiting), 허락된 해제, 내가 답할 요청(UnlockApprove) */
@Composable
fun UnlockCards(challenge: Challenge, myId: String, refreshKey: Int, onRequest: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<UnlockRequest>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val offline = stringResource(R.string.offline)
    val closed = stringResource(R.string.err_closed)
    // 답을 보낸 뒤 목록을 새로 받을 때까지 버튼을 막아요. 두 번 누르면 이미 끝난 요청이라는 오류가 나와요.
    var answering by remember { mutableStateOf(false) }
    LaunchedEffect(refreshKey, reload) {
        runCatching { repo.unlockRequests() }.onSuccess { list = it }
        answering = false
    }
    val names = challenge.members.associate { it.userId to it.nickname }
    val now = System.currentTimeMillis()
    val here = list.filter { it.challengeId == challenge.id }
    val mine = here.filter { it.requester == myId }
    // 이 도전은 동의했지만 같은 앱을 줄이는 다른 도전의 답이 남았으면 아직 풀리지 않아요.
    val pendingAsks = list.filter { it.requester == myId && it.status == "pending" }
    val waiting = mine.firstOrNull { it.status == "pending" }
        ?: mine.firstOrNull { m -> m.status == "approved" && m.grantUntil == null }?.let { m -> pendingAsks.firstOrNull { it.askId == m.askId } }
    val granted = mine.firstOrNull { it.status == "approved" && (it.grantUntil?.toEpochMilliseconds() ?: 0) > now }
    val toAnswer = here.filter { it.requester != myId && it.status == "pending" && it.votes[myId] == null }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        toAnswer.forEach { r ->
            Card {
                Text(stringResource(R.string.approve_head, names[r.requester].orEmpty(), stringResource(durationName(r.duration))), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                r.reason?.let { Text("“$it”", fontSize = 14.sp, color = MumchitColors.FgSecondary) }
                Text(stringResource(R.string.unlock_counts), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 거절 문구가 더 길어서 자리를 더 줘요.
                    Box(Modifier.weight(0.6f)) {
                        UiButton(stringResource(R.string.deny), {
                            answering = true
                            scope.launch { runCatching { repo.vote(r.id, false) }.onSuccess { reload++ }.onFailure { answering = false; error = if ((it as? ApiException)?.code == "REQUEST_CLOSED") closed else offline } }
                        }, variant = ButtonVariant.WEAK, enabled = !answering)
                    }
                    Box(Modifier.weight(0.4f)) {
                        UiButton(stringResource(R.string.approve), {
                            answering = true
                            scope.launch { runCatching { repo.vote(r.id, true) }.onSuccess { reload++ }.onFailure { answering = false; error = if ((it as? ApiException)?.code == "REQUEST_CLOSED") closed else offline } }
                        }, enabled = !answering)
                    }
                }
            }
        }
        when {
            granted != null -> Card {
                Text(stringResource(R.string.granted_until, AppLanguage.dateTime(context, granted.grantUntil!!.toEpochMilliseconds())), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.unlock_counts), fontSize = 13.sp, color = MumchitColors.FgTertiary)
            }
            waiting != null -> Card {
                Text(stringResource(R.string.waiting_head), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (waiting.challengeId != challenge.id || pendingAsks.count { it.askId == waiting.askId } > 1)
                    Text(stringResource(R.string.waiting_other), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgSecondary)
                Text(stringResource(R.string.waiting_until, AppLanguage.dateTime(context, waiting.expiresAt.toEpochMilliseconds())), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                UiButton(stringResource(R.string.cancel_request), {
                    scope.launch { runCatching { repo.cancelUnlock(waiting.id) }.onSuccess { reload++ }.onFailure { error = offline } }
                }, variant = ButtonVariant.GHOST, large = false)
            }
            challenge.status == "active" -> UiButton(stringResource(R.string.unlock_open), onRequest, variant = ButtonVariant.WEAK)
        }
        error?.let { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MumchitColors.Gray50).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

private fun durationName(d: String) = when (d) {
    "today" -> R.string.dur_today
    "until_end" -> R.string.dur_end
    else -> R.string.dur_1h
}

/** 앱 상세나 도전 화면에서 제한을 풀려고 할 때: 그 앱을 줄이는 진행 중 도전을 모두 찾아 요청 화면을 열어요. */
@Composable
fun UnlockForAppScreen(pkg: String, onBack: () -> Unit, onSent: () -> Unit = onBack) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    var targets by remember { mutableStateOf<List<Challenge>>(emptyList()) }
    var missing by remember { mutableStateOf(false) }
    val myId = repo.myId().orEmpty()
    LaunchedEffect(pkg) {
        runCatching { repo.list() }.onSuccess { l ->
            targets = l.filter { c -> c.status == "active" && c.me(myId)?.let { it.app == pkg && !it.forfeited } == true }
            missing = targets.isEmpty()
        }.onFailure { missing = true }
    }
    when {
        targets.isNotEmpty() -> UnlockRequestScreen(targets, myId, onBack, onSent)
        missing -> Column(Modifier.fillMaxSize().padding(16.dp)) {
            UiTopNav(onBack = onBack)
            Text(stringResource(R.string.unlock_no_challenge), fontSize = 16.sp)
        }
        else -> Box(Modifier.fillMaxSize())
    }
}
