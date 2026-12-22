package app.mumchit.feature.account

import app.mumchit.core.design.MumchitSheet
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.mumchit.core.account.InvitePreview
import app.mumchit.core.account.SocialRepository
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiAppInitial
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.Josa
import kotlinx.coroutines.launch

/** 응원 글자 수(화면 디자인의 직접 쓰기 30자) */
private const val CHEER_MAX = 30

/** FriendInvite: 친구 탭 첫 화면. 도전 목록은 다음 PR에서 더해요. */
@Composable
fun FriendsHomeScreen(onChallenge: (Friend) -> Unit, onOpen: (Challenge) -> Unit, refreshKey: Int = 0, onLinkChallenge: () -> Unit = {}, onPickMany: () -> Unit = {}) {
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    val scope = rememberCoroutineScope()
    var friends by remember { mutableStateOf<List<Friend>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var manage by remember { mutableStateOf<Friend?>(null) }
    var cheerTo by remember { mutableStateOf<Friend?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val offline = stringResource(R.string.offline)
    val shareText = stringResource(R.string.invite_share_text)
    val shareTitle = stringResource(R.string.invite_share_title)

    val challengeRepo = remember { ChallengeRepository.get(context) }
    var challenges by remember { mutableStateOf<List<Challenge>>(emptyList()) }
    val myId = challengeRepo.myId()
    LaunchedEffect(reload, refreshKey) {
        runCatching { social.friends() }.onSuccess { friends = it; loadFailed = false }.onFailure { loadFailed = true }
        runCatching { challengeRepo.list() }.onSuccess { challenges = it }
    }

    Column(Modifier.fillMaxSize()) {
        UiTopNav(title = stringResource(R.string.friends_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                UiCallout(stringResource(R.string.invite_card_title), stringResource(R.string.invite_card_body), brand = true)
                Gap(8)
                UiButton(stringResource(R.string.invite_send), {
                    scope.launch {
                        runCatching { social.createInvite() }
                            .onSuccess { inv ->
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "$shareText ${inv.url}")
                                context.startActivity(Intent.createChooser(send, shareTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                            .onFailure { message = offline }
                    }
                })
            }
            if (myId != null) ChallengeSections(challenges, myId, onOpen)
            Gap(12)
            UiTextLink(stringResource(R.string.pick_many), { onPickMany() }, Modifier.padding(horizontal = 16.dp))
            UiTextLink(stringResource(R.string.link_challenge), { onLinkChallenge() }, Modifier.padding(horizontal = 16.dp))
            Gap(20)
            val list = friends
            Text(stringResource(R.string.my_friends, list?.size ?: 0), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Gap(4)
            when {
                loadFailed && list == null -> Text(offline, fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(16.dp))
                list == null -> Unit
                list.isEmpty() -> Text(stringResource(R.string.no_friends), fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(16.dp))
                else -> list.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        UiAppInitial(f.nickname)
                        Spacer(Modifier.width(12.dp))
                        Text(f.nickname, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onChallenge(f) }) { Text(stringResource(R.string.challenge), color = MumchitColors.SkyText) }
                        TextButton(onClick = { cheerTo = f }) { Text(stringResource(R.string.cheer), color = MumchitColors.FgSecondary) }
                        TextButton(onClick = { manage = f }) { Text(stringResource(R.string.manage), color = MumchitColors.FgSecondary) }
                    }
                }
            }
            message?.let { Text(it, fontSize = 13.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(16.dp)) }
            Gap(24)
        }
    }

    manage?.let { f -> FriendManageSheet(f, onDismiss = { manage = null }, onChanged = { manage = null; reload++ }) }
    cheerTo?.let { f -> CheerSheet(f, onDismiss = { cheerTo = null }) { msg -> cheerTo = null; message = msg } }
}

/** 친구 탭의 도전 목록: 받은 요청, 진행 중과 시작 대기, 보낸 요청, 결과 */
@Composable
private fun ChallengeSections(list: List<Challenge>, myId: String, onOpen: (Challenge) -> Unit) {
    val received = list.filter { c -> c.status == "sent" && c.me(myId)?.accept == "pending" }
    val live = list.filter { it.status == "active" || it.status == "waiting" }
    val sent = list.filter { it.status == "sent" && it.creatorId == myId }
    val ended = list.filter { it.status == "finished" }.take(3)
    @Composable
    fun section(title: Int, items: List<Challenge>, line: @Composable (Challenge) -> String) {
        if (items.isEmpty()) return
        Gap(16)
        Text(stringResource(title), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
        items.forEach { c ->
            val other = c.others(myId).firstOrNull()
            Row(Modifier.fillMaxWidth().clickable { onOpen(c) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                UiAppInitial(other?.nickname ?: "?")
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(other?.nickname.orEmpty(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(line(c), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                }
                Text(stringResource(R.string.view), fontSize = 14.sp, color = MumchitColors.SkyText)
            }
        }
    }
    val label = { c: Challenge -> (c.members.firstOrNull { it.userId == c.creatorId }?.appLabel).orEmpty() }
    section(R.string.sec_received, received) { c -> stringResource(R.string.line_received, label(c), c.days) }
    section(R.string.sec_live, live) { c ->
        if (c.status == "waiting") stringResource(R.string.line_waiting, label(c), c.days) else stringResource(R.string.line_live, label(c), c.days)
    }
    section(R.string.sec_sent, sent) { c -> stringResource(R.string.line_sent, label(c), c.days) }
    section(R.string.sec_ended, ended) { c -> stringResource(R.string.line_ended, label(c), c.days) }
}

private enum class Confirm { UNFRIEND, BLOCK, REPORT }

/** FriendManage + FriendUnfriendConfirm + FriendBlockConfirm + ReportSheet */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FriendManageSheet(friend: Friend, onDismiss: () -> Unit, onChanged: () -> Unit) {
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
private fun SheetRow(title: String, detail: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, fontSize = 16.sp)
        Text(detail, fontSize = 13.sp, color = MumchitColors.FgTertiary)
    }
}

/** 되돌리기 어려운 동작이라 확인 버튼만 빨간색이에요. */
@Composable
private fun ConfirmDialog(title: String, body: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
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
private fun ReportSheet(friend: Friend, cheerId: String? = null, onDismiss: () -> Unit, onDone: () -> Unit) {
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
    val presets = stringArrayResource(R.array.cheer_presets)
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
            OutlinedTextField(text, { if (it.length <= CHEER_MAX) text = it }, Modifier.fillMaxWidth(),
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
                        error = if (e.code == "CHEER_LIMIT") limit else offline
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

/** 받은 친구 초대. 링크로 앱이 열렸을 때 로그인과 닉네임을 마치면 보여줘요. */
@Composable
fun InviteReceivedScreen(code: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<InvitePreview?>(null) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        try {
            preview = social.preview(code)
        } catch (e: ApiException) {
            errorCode = e.code
        } catch (_: Exception) {
            errorCode = "OFFLINE"
        }
    }
    val p = preview
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val failed = errorCode != null || (p != null && !p.valid)
        Mascot(if (failed) Mood.WORRIED else Mood.CHEER, 140)
        Gap(16)
        when {
            failed -> {
                Text(stringResource(inviteError(errorCode)), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Gap(24)
                UiButton(stringResource(R.string.close), onDone)
            }
            p == null -> Unit
            p.kind == "challenge" -> ChallengeLinkInvite(code, p, onDone) { errorCode = it }
            else -> {
                val name = p.inviterNickname.orEmpty()
                Text(stringResource(R.string.invite_from, name), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Gap(8)
                Text(stringResource(R.string.invite_from_body), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
                Gap(24)
                UiButton(stringResource(R.string.invite_accept, Josa.gwaWa(name)), {
                    busy = true
                    scope.launch {
                        try {
                            social.accept(code); onDone()
                        } catch (e: ApiException) {
                            errorCode = e.code
                        } catch (_: Exception) {
                            errorCode = "OFFLINE"
                        } finally {
                            busy = false
                        }
                    }
                }, enabled = !busy)
                UiButton(stringResource(R.string.invite_later), onDone, variant = ButtonVariant.GHOST, large = false)
            }
        }
    }
}

/** 링크로 받은 도전. 수락하면 친구 맺기와 도전 수락이 한 번에 돼요(9.3의 4번). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChallengeLinkInvite(code: String, p: InvitePreview, onDone: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val social = remember { SocialRepository.get(context) }
    val challenges = remember { ChallengeRepository.get(context) }
    val db = remember { app.mumchit.core.data.MumchitDatabase.get(context) }
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    val name = p.inviterNickname.orEmpty()
    val label = p.appLabel.orEmpty()

    fun accept(app: String?, appLabel: String?, goal: Int?) {
        busy = true
        scope.launch {
            try {
                social.accept(code, app, appLabel, goal, app?.let { challenges.baseline(it) })
                runCatching { challenges.list() }
                onDone()
            } catch (e: ApiException) {
                onError(e.code)
            } catch (_: Exception) {
                onError("OFFLINE")
            } finally {
                busy = false
            }
        }
    }

    Text(stringResource(R.string.link_invite_head, name, p.days ?: 0), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Gap(8)
    val bet = p.bet
    Text(
        if (bet != null) stringResource(R.string.link_invite_line_bet, label, bet) else stringResource(R.string.link_invite_line, label),
        fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center,
    )
    p.criterion?.let { Gap(4); Text(criterionName(it), fontSize = 14.sp, color = MumchitColors.FgTertiary) }
    Gap(24)
    UiButton(stringResource(R.string.accept), { accept(p.appPackage, p.appLabel, null) }, enabled = !busy && p.appPackage != null)
    UiTextLink(stringResource(R.string.other_app), { pick = true })
    UiButton(stringResource(R.string.invite_later), onDone, variant = ButtonVariant.GHOST, large = false)

    if (pick) {
        var chosen by remember { mutableStateOf(p.appPackage) }
        var goal by remember { mutableIntStateOf(5) }
        MumchitSheet(onDismissRequest = { pick = false }) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.create_app), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                val options = listOfNotNull(p.appPackage?.let { it to label }) + apps.filter { it.enabled && it.pkg != p.appPackage }.map { it.pkg to it.label }
                options.forEach { (pkg, l) ->
                    UiSelectCard(if (pkg == p.appPackage) stringResource(R.string.same_app, l) else l, { chosen = pkg }, on = chosen == pkg, mode = SelectMode.RADIO)
                }
                val needGoal = chosen != p.appPackage || p.criterion == "goal_days"
                if (needGoal) app.mumchit.core.design.UiStepper(stringResource(R.string.daily_goal), goal, { goal = it }, 0, 30)
                UiButton(stringResource(R.string.accept_this), {
                    pick = false
                    accept(chosen, options.firstOrNull { it.first == chosen }?.second, if (needGoal) goal else null)
                }, enabled = chosen != null && !busy)
            }
        }
    }
}

/** InviteUnavailable 문구. INVITE_BLOCKED도 "열 수 없는 초대예요"로만 보여줘요(개발 스펙 10장). */
private fun inviteError(code: String?) = when (code) {
    "INVITE_TAKEN" -> R.string.invite_taken
    "INVITE_SELF" -> R.string.invite_self
    "INVITE_EXPIRED" -> R.string.invite_expired
    "INVITE_CANCELED" -> R.string.invite_canceled
    "OFFLINE" -> R.string.offline
    else -> R.string.invite_unavailable
}
