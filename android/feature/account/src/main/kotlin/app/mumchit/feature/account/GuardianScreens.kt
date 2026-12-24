package app.mumchit.feature.account

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.mumchit.core.account.AccountConfig
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.AccountRules
import app.mumchit.core.account.AfterLogin
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.GuardianAsk
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.LegalDoc
import app.mumchit.core.design.LegalDocScreen
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitSheet
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiPageHeading
import app.mumchit.core.design.UiTopNav
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 답을 확인하는 간격. 기다리는 화면이 보일 때만 확인하고 점점 뜸해져요. */
private const val POLL_FIRST_MS = 5_000L
private const val POLL_MAX_MS = 60_000L

/**
 * 만 14세 미만의 가입 전 화면: GuardianAsk(부탁하기), GuardianWait(기다리기), GuardianReady(가입하기), GuardianNo(동의받지 못함).
 * 여기까지는 로그인도 개인정보도 없어요. 부탁한 기록은 이 휴대폰에만 있어요.
 */
@Composable
fun GuardianFlow(inviter: String?, inviteCode: String?, onBack: () -> Unit, onAlone: () -> Unit, onLogin: (AfterLogin) -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val ask by repo.guardianAsk.collectAsState(initial = null)
    var status by remember(ask?.id) { mutableStateOf("pending") }
    // 부탁을 보내기 전이거나 다시 부탁하려고 하면 부탁하기 화면을 보여줘요.
    var asking by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) { if (asking == null) asking = repo.guardianAsk.first() == null }

    LaunchedEffect(ask?.id, asking) {
        val a = ask ?: return@LaunchedEffect
        if (asking != false) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var wait = POLL_FIRST_MS
            while (true) {
                runCatching { repo.guardianStatus(a) }.onSuccess { status = it }
                if (status != "pending") break
                delay(wait)
                wait = (wait * 3 / 2).coerceAtMost(POLL_MAX_MS)
            }
        }
    }
    BackHandler { if (asking == true && ask != null && status == "pending") asking = false else onBack() }

    fun again() { scope.launch { if (status != "pending") repo.clearGuardian(); asking = true } }
    when {
        asking == null -> Unit
        asking == true -> GuardianAskScreen(inviter, inviteCode, onBack, onAlone) { asking = false }
        status == "agreed" -> GuardianReadyScreen(onBack, onLogin)
        status == "pending" -> GuardianResultScreen(Mood.CALM, R.string.guardian_wait_title, R.string.guardian_wait_body,
            R.string.guardian_alone, R.string.guardian_again, onBack, onAlone, ::again)
        status == "expired" -> GuardianResultScreen(Mood.CALM, R.string.guardian_late_title, R.string.guardian_late_body,
            R.string.guardian_again, R.string.guardian_alone, onBack, ::again, onAlone)
        else -> GuardianResultScreen(Mood.WORRIED, R.string.guardian_no_title, R.string.guardian_no_body,
            R.string.guardian_no_alone, R.string.guardian_no_again, onBack, onAlone, ::again)
    }
}

/** Under14: 한국어가 아닌 화면에서 만 14세 미만에게 혼자 쓰는 기능을 안내해요. */
@Composable
internal fun Under14Screen(onBack: () -> Unit, onAlone: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack)
        GuardianHead(Mood.CALM, stringResource(R.string.under14_title), stringResource(R.string.under14_body), Modifier.weight(1f))
        Column(Modifier.padding(16.dp)) { UiButton(stringResource(R.string.guardian_alone), onAlone) }
    }
}

/** GuardianAsk, GuardianAskInviter: 보호자에게 부탁하기. 초대한 사람이 있으면 그 사람에게 바로 부탁할 수 있어요. */
@Composable
private fun GuardianAskScreen(inviter: String?, inviteCode: String?, onBack: () -> Unit, onAlone: () -> Unit, onAsked: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    var byLink by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val toInviter = inviter != null && inviteCode != null && !byLink

    /** 이미 만든 부탁이 있으면 같은 링크를 다시 써요. */
    suspend fun current(): GuardianAsk = repo.guardianAsk.first() ?: repo.createGuardianAsk()

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Gap(24)
            Mascot(Mood.CALM, 128)
            Gap(16)
            Text(stringResource(R.string.guardian_ask_title), fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Gap(8)
            Text(stringResource(R.string.guardian_ask_sub), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
            Gap(20)
            Text(stringResource(R.string.guardian_ask_note), fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
            error?.let { Gap(16); Text(guardianError(it), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.CriticalText, textAlign = TextAlign.Center) }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (toInviter) {
                UiButton(stringResource(R.string.guardian_ask_inviter, inviter.orEmpty()), {
                    busy = true; error = null
                    scope.launch {
                        runCatching { repo.askInviter(current(), inviteCode.orEmpty()) }.onSuccess { onAsked() }.onFailure {
                            error = it
                            // 초대한 사람이 보호자가 될 수 없으면 링크로 부탁하는 길을 바로 보여줘요.
                            if ((it as? ApiException)?.code == "GUARDIAN_CANNOT_ASK") byLink = true
                        }
                        busy = false
                    }
                }, enabled = !busy, loading = busy)
                UiButton(stringResource(R.string.guardian_ask_other), { byLink = true }, variant = ButtonVariant.WEAK, enabled = !busy)
            } else {
                ShareActions(stringResource(R.string.guardian_ask_kakao), { error = null; guardianShare(context, current()) }, { error = it }, onAsked)
            }
            UiButton(stringResource(R.string.guardian_alone), onAlone, variant = ButtonVariant.GHOST, large = false)
        }
    }
}

private fun guardianShare(context: Context, ask: GuardianAsk) = ShareContent(
    KakaoCard(
        line1 = "", line2 = "",
        title = context.getString(R.string.guardian_kakao_title),
        description = context.getString(R.string.guardian_kakao_desc),
        button = context.getString(R.string.guardian_kakao_button),
        url = ask.url,
    ),
    text = context.getString(R.string.guardian_share_text) + " " + ask.url,
    image = AccountConfig.GUARDIAN_IMAGE,
)

@Composable
private fun GuardianResultScreen(
    mood: Mood, title: Int, body: Int, main: Int, second: Int, onBack: () -> Unit, onMain: () -> Unit, onSecond: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack)
        GuardianHead(mood, stringResource(title), stringResource(body), Modifier.weight(1f))
        Column(Modifier.padding(16.dp)) {
            UiButton(stringResource(main), onMain)
            UiButton(stringResource(second), onSecond, variant = ButtonVariant.GHOST, large = false)
        }
    }
}

@Composable
private fun GuardianHead(mood: Mood, title: String, body: String, modifier: Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(mood, 140)
        Gap(16)
        Text(title, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Gap(8)
        Text(body, fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
    }
}

/** GuardianReady: 보호자가 동의했어요. 여기서 바로 로그인해요. */
@Composable
private fun GuardianReadyScreen(onBack: () -> Unit, onLogin: (AfterLogin) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack)
        GuardianHead(Mood.CHEER2, stringResource(R.string.guardian_ready_title), stringResource(R.string.guardian_ready_body), Modifier.weight(1f))
        Column(Modifier.padding(16.dp)) { LoginButtons(onLogin) }
    }
}

private enum class ConsentStep { CONSENT, EMAIL, MAIL, DONE, NO }

/**
 * GuardianConsent, GuardianEmail, GuardianMail, GuardianDone: 초대한 사람이 앱에서 보호자로 동의하기.
 * 동의는 받은 메일에 답장해야 끝나서, GuardianMail에서 답장이 왔는지 확인해요.
 * 이미 멈칫을 쓰는 사람이라 서비스 소개 없이 바로 동의 내용을 보여줘요.
 */
@Composable
fun GuardianConsentScreen(requestId: String, mailHint: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (mailHint == null) ConsentStep.CONSENT else ConsentStep.MAIL) }
    var sentTo by remember { mutableStateOf(mailHint.orEmpty()) }
    var sentAgain by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var policy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    if (policy) {
        LegalDocScreen(LegalDoc.Privacy) { policy = false }
        return
    }

    fun send(onOk: () -> Unit, call: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            runCatching { call() }.onSuccess { onOk() }.onFailure { error = it }
            busy = false
        }
    }
    BackHandler(step == ConsentStep.EMAIL) { error = null; step = ConsentStep.CONSENT }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(step) {
        if (step != ConsentStep.MAIL) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var wait = POLL_FIRST_MS
            while (step == ConsentStep.MAIL) {
                runCatching { repo.guardianAskState(requestId) }.onSuccess {
                    when (it) {
                        "pending" -> Unit
                        "agreed" -> step = ConsentStep.DONE
                        else -> step = ConsentStep.NO
                    }
                }
                delay(wait)
                wait = (wait * 3 / 2).coerceAtMost(POLL_MAX_MS)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        when (step) {
            ConsentStep.CONSENT -> {
                UiTopNav(onBack = onDone)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    UiPageHeading(stringResource(R.string.guardian_consent_title), stringResource(R.string.guardian_consent_sub))
                    Gap(12)
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.Gray50).padding(16.dp)) {
                            Text(stringResource(R.string.guardian_info_head), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Gap(10)
                            PrivacyLine(stringResource(R.string.guardian_info_what_k), stringResource(R.string.guardian_info_what_v))
                            PrivacyLine(stringResource(R.string.privacy_why_k), stringResource(R.string.guardian_info_why_v))
                            PrivacyLine(stringResource(R.string.privacy_keep_k), stringResource(R.string.guardian_info_keep_v))
                        }
                        Gap(10)
                        Text(stringResource(R.string.guardian_info_alone), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgSecondary)
                        Gap(4)
                        LinkRow(stringResource(R.string.guardian_see_q)) { sheet = true }
                        LinkRow(stringResource(R.string.privacy_more)) { policy = true }
                    }
                }
                Column(Modifier.padding(16.dp)) {
                    error?.let { Text(guardianError(it), Modifier.padding(bottom = 8.dp), fontSize = 13.sp, color = MumchitColors.CriticalText) }
                    UiButton(stringResource(R.string.guardian_agree_next), { error = null; step = ConsentStep.EMAIL }, enabled = !busy)
                    UiButton(stringResource(R.string.guardian_not_me), { send(onDone) { repo.refuseGuardian(requestId) } }, variant = ButtonVariant.GHOST, large = false, enabled = !busy)
                }
            }
            ConsentStep.EMAIL -> {
                val ok = AccountRules.isGuardianName(name) && AccountRules.isEmail(email)
                UiTopNav(onBack = { error = null; step = ConsentStep.CONSENT })
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    UiPageHeading(stringResource(R.string.guardian_email_title), stringResource(R.string.guardian_email_sub))
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(name, { if (it.length <= 20) name = it }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(stringResource(R.string.guardian_name)) })
                        OutlinedTextField(email, { if (it.length <= 254) email = it }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text(stringResource(R.string.guardian_email)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                        Text(stringResource(R.string.guardian_email_note), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgTertiary)
                        error?.let { Text(guardianError(it), fontSize = 13.sp, color = MumchitColors.CriticalText) }
                    }
                }
                Column(Modifier.padding(16.dp)) {
                    UiButton(stringResource(R.string.guardian_email_send), {
                        send({ sentTo = email.trim(); sentAgain = false; step = ConsentStep.MAIL }) { repo.mailGuardian(requestId, name.trim(), email.trim()) }
                    }, enabled = ok && !busy, loading = busy)
                }
            }
            ConsentStep.MAIL -> {
                UiTopNav(onBack = onDone)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    UiPageHeading(stringResource(R.string.guardian_mail_title), stringResource(R.string.guardian_mail_sub, sentTo))
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.guardian_mail_how), fontSize = 15.sp, lineHeight = 23.sp)
                        Text(stringResource(R.string.guardian_mail_note), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgSecondary)
                        if (sentAgain) Text(stringResource(R.string.guardian_mail_sent_again), fontSize = 13.sp, color = MumchitColors.SkyText)
                        error?.let { Text(guardianError(it), fontSize = 13.sp, color = MumchitColors.CriticalText) }
                    }
                }
                Column(Modifier.padding(16.dp)) {
                    UiButton(stringResource(R.string.ok), onDone)
                    UiButton(stringResource(R.string.guardian_mail_again), { sentAgain = false; send({ sentAgain = true }) { repo.mailGuardianAgain(requestId) } },
                        variant = ButtonVariant.GHOST, large = false, enabled = !busy)
                    UiButton(stringResource(R.string.guardian_mail_other), { error = null; step = ConsentStep.EMAIL }, variant = ButtonVariant.GHOST, large = false, enabled = !busy)
                }
            }
            ConsentStep.NO -> {
                GuardianHead(Mood.CALM, stringResource(R.string.guardian_refused_title), stringResource(R.string.guardian_refused_body), Modifier.weight(1f))
                Column(Modifier.padding(16.dp)) { UiButton(stringResource(R.string.ok), onDone) }
            }
            ConsentStep.DONE -> {
                GuardianHead(Mood.CHEER2, stringResource(R.string.guardian_done_title), stringResource(R.string.guardian_done_body), Modifier.weight(1f))
                Column(Modifier.padding(16.dp)) { UiButton(stringResource(R.string.ok), onDone) }
            }
        }
    }
    if (sheet) MumchitSheet({ sheet = false }, footer = { UiButton(stringResource(R.string.guardian_see_ok), { sheet = false }) }) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.guardian_see_title), fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
            Gap(8)
            Text(stringResource(R.string.guardian_see_sub), fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary)
            Gap(16)
            PrivacyLine(stringResource(R.string.guardian_see_yes_k), stringResource(R.string.guardian_see_yes_v), 80)
            PrivacyLine(stringResource(R.string.guardian_see_no_k), stringResource(R.string.guardian_see_no_v), 80)
            PrivacyLine(stringResource(R.string.guardian_see_never_k), stringResource(R.string.guardian_see_never_v), 80)
        }
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MumchitColors.SkyText)
        UiIcon(MIcon.ChevronRight, MumchitColors.SkyText, size = 16.dp)
    }
}

/** 보호자 동의 오류를 다음에 할 일이 보이는 문구로 */
@Composable
private fun guardianError(e: Throwable): String = stringResource(when ((e as? ApiException)?.code) {
    "GUARDIAN_NOT_READY" -> R.string.err_guardian_not_ready
    "GUARDIAN_CANNOT_ASK" -> R.string.err_guardian_cannot_ask
    "GUARDIAN_CLOSED" -> R.string.err_guardian_closed
    "REQUEST_COOLDOWN" -> R.string.err_guardian_cooldown
    "MAIL_LIMIT" -> R.string.err_mail_limit
    "MAIL_BUSY" -> R.string.err_mail_busy
    "MAIL_FAILED" -> R.string.err_mail_failed
    "BAD_REQUEST" -> R.string.err_guardian_input
    else -> R.string.offline
})
