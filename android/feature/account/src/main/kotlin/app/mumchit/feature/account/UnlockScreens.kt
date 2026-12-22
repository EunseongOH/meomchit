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
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiTopNav
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val REASON_MAX = 40
private val DURATIONS = listOf("1h" to R.string.dur_1h, "today" to R.string.dur_today, "until_end" to R.string.dur_end)

/** UnlockRequest: 도전 앱 제한 해제 허락 요청 */
@Composable
fun UnlockRequestScreen(challenge: Challenge, myId: String, onBack: () -> Unit, onSent: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    val scope = rememberCoroutineScope()
    val me = challenge.me(myId)
    val others = challenge.others(myId)
    var duration by remember { mutableStateOf("1h") }
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val pending = stringResource(R.string.err_request_pending)
    val cooldown = stringResource(R.string.err_request_cooldown)
    val offline = stringResource(R.string.offline)
    val label = me?.appLabel ?: me?.app.orEmpty()
    val needed = others.size / 2 + 1
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.unlock_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.unlock_head, label), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (others.size <= 1) stringResource(R.string.unlock_who_one, others.firstOrNull()?.nickname.orEmpty())
                    else stringResource(R.string.unlock_who_many, others.size, needed),
                    fontSize = 14.sp, color = MumchitColors.FgSecondary,
                )
                Gap(8)
                DURATIONS.forEach { (key, res) -> UiSelectCard(stringResource(res), { duration = key }, on = duration == key, mode = SelectMode.RADIO) }
                OutlinedTextField(reason, { if (it.length <= REASON_MAX) reason = it }, Modifier.fillMaxWidth(), singleLine = true,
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
                        repo.requestUnlock(challenge.id, app, duration, reason.trim().ifEmpty { null }); onSent()
                    } catch (e: ApiException) {
                        error = when (e.code) { "REQUEST_PENDING" -> pending; "REQUEST_COOLDOWN" -> cooldown; else -> offline }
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
    LaunchedEffect(refreshKey, reload) { runCatching { repo.unlockRequests() }.onSuccess { l -> list = l.filter { it.challengeId == challenge.id } } }
    val names = challenge.members.associate { it.userId to it.nickname }
    val fmt = SimpleDateFormat("M월 d일 a h:mm", Locale.KOREAN)
    val now = System.currentTimeMillis()
    val mine = list.filter { it.requester == myId }
    val waiting = mine.firstOrNull { it.status == "pending" }
    val granted = mine.firstOrNull { it.status == "approved" && (it.grantUntil?.toEpochMilliseconds() ?: 0) > now }
    val toAnswer = list.filter { it.requester != myId && it.status == "pending" && it.votes[myId] == null }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        toAnswer.forEach { r ->
            Card {
                Text(stringResource(R.string.approve_head, names[r.requester].orEmpty(), stringResource(durationName(r.duration))), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                r.reason?.let { Text("“$it”", fontSize = 14.sp, color = MumchitColors.FgSecondary) }
                Text(stringResource(R.string.unlock_counts), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        UiButton(stringResource(R.string.deny), {
                            scope.launch { runCatching { repo.vote(r.id, false) }.onSuccess { reload++ }.onFailure { error = if ((it as? ApiException)?.code == "REQUEST_CLOSED") closed else offline } }
                        }, variant = ButtonVariant.WEAK, large = false)
                    }
                    Box(Modifier.weight(1f)) {
                        UiButton(stringResource(R.string.approve), {
                            scope.launch { runCatching { repo.vote(r.id, true) }.onSuccess { reload++ }.onFailure { error = if ((it as? ApiException)?.code == "REQUEST_CLOSED") closed else offline } }
                        }, large = false)
                    }
                }
            }
        }
        when {
            granted != null -> Card {
                Text(stringResource(R.string.granted_until, fmt.format(Date(granted.grantUntil!!.toEpochMilliseconds()))), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.unlock_counts), fontSize = 13.sp, color = MumchitColors.FgTertiary)
            }
            waiting != null -> Card {
                Text(stringResource(R.string.waiting_head), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.waiting_until, fmt.format(Date(waiting.expiresAt.toEpochMilliseconds()))), fontSize = 13.sp, color = MumchitColors.FgTertiary)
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

/** 앱 상세에서 "제한 풀기 허락 요청"을 눌렀을 때: 그 앱이 걸린 진행 중 도전을 찾아 요청 화면을 열어요. */
@Composable
fun UnlockForAppScreen(pkg: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { ChallengeRepository.get(context) }
    var target by remember { mutableStateOf<Challenge?>(null) }
    var missing by remember { mutableStateOf(false) }
    val myId = repo.myId().orEmpty()
    LaunchedEffect(pkg) {
        runCatching { repo.list() }.onSuccess { l ->
            target = l.firstOrNull { it.status == "active" && it.me(myId)?.app == pkg }
            missing = target == null
        }.onFailure { missing = true }
    }
    val t = target
    when {
        t != null -> UnlockRequestScreen(t, myId, onBack, onBack)
        missing -> Column(Modifier.fillMaxSize().padding(16.dp)) {
            UiTopNav(onBack = onBack)
            Text(stringResource(R.string.unlock_no_challenge), fontSize = 16.sp)
        }
        else -> Box(Modifier.fillMaxSize())
    }
}
