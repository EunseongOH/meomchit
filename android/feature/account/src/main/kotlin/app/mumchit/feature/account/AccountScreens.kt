package app.mumchit.feature.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.account.AccountConfig
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.AccountRules
import app.mumchit.core.account.AfterLogin
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.Consent
import app.mumchit.core.account.LoginProvider
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiCheckbox
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.engine.Typing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** FriendStart: 같이 줄이기 시작(로그인). 친구 기능을 쓸 때만 로그인해요. */
@Composable
fun FriendStartScreen(onResult: (AfterLogin) -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    var more by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.login_failed)

    fun login(provider: LoginProvider) {
        val activity = context.activity() ?: return
        busy = true
        error = null
        scope.launch {
            try {
                val result = when (provider) {
                    LoginProvider.KAKAO -> repo.signInWithIdToken(provider, LoginSdks.kakaoIdToken(activity))
                    LoginProvider.GOOGLE -> repo.signInWithIdToken(provider, LoginSdks.googleIdToken(activity))
                    LoginProvider.NAVER -> repo.signInWithNaver(LoginSdks.naverAccessToken(activity))
                }
                onResult(result)
            } catch (_: LoginCanceled) {
                // 창을 닫았으면 아무 말도 하지 않아요.
            } catch (_: Exception) {
                error = failed
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(48)
        Mascot(Mood.CHEER2, 128)
        Gap(16)
        Text(stringResource(R.string.start_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Gap(8)
        Text(stringResource(R.string.start_body), fontSize = 15.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
        Gap(24)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(R.string.point1, R.string.point2, R.string.point3).forEachIndexed { i, res ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", fontWeight = FontWeight.Bold, color = MumchitColors.SkyText, modifier = Modifier.padding(end = 12.dp))
                    Text(stringResource(res), fontSize = 15.sp)
                }
            }
        }
        Gap(32)
        ProviderButton(stringResource(R.string.kakao), AccountConfig.kakaoReady, busy, kakao = true) { login(LoginProvider.KAKAO) }
        Gap(8)
        if (!more) {
            UiTextLink(stringResource(R.string.other_ways), { more = true })
        } else {
            ProviderButton(stringResource(R.string.naver), AccountConfig.naverReady, busy) { login(LoginProvider.NAVER) }
            Gap(8)
            ProviderButton(stringResource(R.string.google), AccountConfig.googleReady, busy) { login(LoginProvider.GOOGLE) }
        }
        error?.let { Gap(8); Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
        if (!AccountConfig.serverReady) {
            Gap(12)
            Text(stringResource(R.string.not_ready), fontSize = 13.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
        }
        Gap(12)
        Text(stringResource(R.string.login_only_friends), fontSize = 13.sp, color = MumchitColors.FgTertiary)
        Gap(24)
    }
}

@Composable
private fun ProviderButton(label: String, ready: Boolean, busy: Boolean, kakao: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = ready && !busy,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (kakao) MumchitColors.Kakao else MumchitColors.Gray100,
            contentColor = MumchitColors.Fg,
        ),
    ) { Text(if (ready) label else stringResource(R.string.provider_not_ready, label), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

/** TermsAgree: 약관 동의 */
@Composable
fun TermsAgreeScreen(onBack: () -> Unit, onAgree: (List<Consent>) -> Unit) {
    val context = LocalContext.current
    var age by remember { mutableStateOf(false) }
    var terms by remember { mutableStateOf(false) }
    var privacy by remember { mutableStateOf(false) }
    var marketing by remember { mutableStateOf(false) }
    val all = age && terms && privacy && marketing
    val required = age && terms && privacy
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiTopNav(onBack = onBack)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.terms_title), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp)
                Gap(6)
                Text(stringResource(R.string.terms_sub), fontSize = 15.sp, color = MumchitColors.FgSecondary)
                Gap(24)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MumchitColors.Gray50)
                    .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(end = 12.dp)) { TextButton(onClick = {
                        val v = !all; age = v; terms = v; privacy = v; marketing = v
                    }) { UiCheckbox(all, round = true) } }
                    Text(stringResource(R.string.terms_all), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
            Gap(8)
            TermRow(stringResource(R.string.term_age), true, age) { age = !age }
            TermRow(stringResource(R.string.term_service), true, terms, onView = { openTerms(context) }) { terms = !terms }
            TermRow(stringResource(R.string.term_privacy), true, privacy, onView = { openTerms(context) }) { privacy = !privacy }
            TermRow(stringResource(R.string.term_marketing), false, marketing) { marketing = !marketing }
            Text(stringResource(R.string.terms_note), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(16.dp))
        }
        Box(Modifier.padding(16.dp)) {
            UiButton(stringResource(R.string.terms_next), {
                val v = AccountRepository.TERMS_VERSION
                onAgree(listOf(Consent("age14", v, age), Consent("terms", v, terms), Consent("privacy", v, privacy), Consent("marketing", v, marketing)))
            }, enabled = required)
        }
    }
}

private fun openTerms(context: Context) {
    // 약관 본문은 web/에 올려요. 도메인이 정해지면 주소를 바꿔요(개발 스펙 13장).
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(context.getString(R.string.terms_url))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun TermRow(label: String, required: Boolean, on: Boolean, onView: (() -> Unit)? = null, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onToggle) { UiCheckbox(on) }
        Text(stringResource(if (required) R.string.required else R.string.optional), fontSize = 14.sp,
            color = if (required) MumchitColors.SkyText else MumchitColors.FgTertiary, modifier = Modifier.padding(end = 6.dp))
        Text(label, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (onView != null) TextButton(onClick = onView) { Text("›", fontSize = 18.sp, color = MumchitColors.FgTertiary) }
    }
}

/** NicknameSetup, NicknameError: 닉네임 정하기. 서버가 정한 겹치지 않는 닉네임을 미리 채워요(기능 명세 7.1). */
@Composable
fun NicknameSetupScreen(onBack: () -> Unit, onSubmit: suspend (String) -> String?) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    var suggested by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableStateOf(0) }
    LaunchedEffect(round) { suggested = repo.suggestNickname() }
    val ready = suggested
    if (ready == null) {
        Column(Modifier.fillMaxSize()) { UiTopNav(onBack = onBack) }
        return
    }
    NicknameForm(
        initial = ready,
        key = round,
        title = stringResource(R.string.nick_title),
        lead = if (ready.isNotEmpty()) stringResource(R.string.nick_auto) else null,
        button = stringResource(R.string.nick_start),
        // 추천을 못 받았으면 비워서 보내요. 서버가 정해 줘요.
        allowEmpty = true,
        onBack = onBack,
        onRefresh = { round++ },
        onSubmit = onSubmit,
    )
}

/** NicknameEdit: 설정에서 닉네임 바꾸기 */
@Composable
fun NicknameEditScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val current by repo.nickname.collectAsState(initial = null)
    val now = current ?: return
    val taken = stringResource(R.string.nick_taken)
    val invalid = stringResource(R.string.nick_chars)
    val failed = stringResource(R.string.login_failed)
    NicknameForm(
        initial = now,
        key = 0,
        title = stringResource(R.string.nick_edit_title),
        lead = null,
        button = stringResource(R.string.nick_save),
        allowEmpty = false,
        onBack = onBack,
        onRefresh = null,
        onSubmit = { name ->
            if (name == now) { onBack(); null } else try {
                repo.changeNickname(name)
                onBack()
                null
            } catch (e: ApiException) {
                when (e.code) {
                    "NICKNAME_TAKEN" -> taken
                    "NICKNAME_INVALID" -> invalid
                    else -> failed
                }
            } catch (_: Exception) {
                failed
            }
        },
    )
}

@Composable
private fun NicknameForm(
    initial: String,
    key: Int,
    title: String,
    lead: String?,
    button: String,
    allowEmpty: Boolean,
    onBack: () -> Unit,
    onRefresh: (() -> Unit)?,
    onSubmit: suspend (String) -> String?,
) {
    var name by remember(initial, key) { mutableStateOf(initial) }
    var serverError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val problem = AccountRules.nicknameProblem(name)
    val localError = when {
        name.isEmpty() -> null
        problem == AccountRules.NicknameProblem.TOO_SHORT -> stringResource(R.string.nick_short)
        problem == AccountRules.NicknameProblem.BAD_CHARS -> stringResource(R.string.nick_chars)
        else -> null
    }
    val canSubmit = !busy && (problem == null || (allowEmpty && name.isEmpty()))
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiTopNav(onBack = onBack)
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp)
                if (lead != null) {
                    Gap(6)
                    Text(lead, fontSize = 15.sp, color = MumchitColors.FgSecondary)
                }
                Gap(24)
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= AccountRules.NICKNAME_MAX) { name = it; serverError = null } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.nick_label)) },
                    singleLine = true,
                    isError = localError != null || serverError != null,
                    supportingText = { Text(serverError ?: localError ?: stringResource(R.string.nick_help)) },
                )
                Text("${name.length}/${AccountRules.NICKNAME_MAX}", fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.align(Alignment.End))
                if (onRefresh != null) UiTextLink(stringResource(R.string.nick_refresh), { serverError = null; onRefresh() })
                Gap(12)
                Text(stringResource(R.string.nick_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
            }
        }
        Box(Modifier.padding(16.dp)) {
            UiButton(button, {
                busy = true
                scope.launch { serverError = onSubmit(name.trim()); busy = false }
            }, enabled = canSubmit)
        }
    }
}

internal fun providerName(p: LoginProvider) = when (p) {
    LoginProvider.KAKAO -> R.string.provider_kakao
    LoginProvider.NAVER -> R.string.provider_naver
    LoginProvider.GOOGLE -> R.string.provider_google
}

/** AccountInfo: 계정 */
@Composable
fun AccountInfoScreen(onBack: () -> Unit, onNickname: () -> Unit, onDelete: () -> Unit, onLoggedOut: () -> Unit, onExport: () -> Unit, onBackup: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    val provider by repo.provider.collectAsState(initial = null)
    val nickname by repo.nickname.collectAsState(initial = null)
    var confirmLogout by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.account_title))
        provider?.let {
            Text(stringResource(R.string.logged_in_with, stringResource(providerName(it))), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        UiListRow(stringResource(R.string.visible_name), value = nickname ?: "", onClick = onNickname)
        UiListRow(stringResource(R.string.backup_title), onClick = onBackup)
        UiListRow(stringResource(R.string.export_title), stringResource(R.string.export_row_detail), onClick = onExport)
        UiListRow(stringResource(R.string.logout), stringResource(R.string.logout_detail), onClick = { confirmLogout = true })
        UiListRow(stringResource(R.string.delete_account), onClick = onDelete)
        Text(stringResource(R.string.account_note), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(16.dp))
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.logout_q)) },
            text = { Text(stringResource(R.string.logout_body)) },
            confirmButton = { TextButton(onClick = { confirmLogout = false; scope.launch { repo.signOut(); onLoggedOut() } }) { Text(stringResource(R.string.logout)) } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = MumchitColors.White,
        )
    }
}

/** DeleteAccount + DeleteConfirm: 확인할 것을 보여주고, 확인 문구를 입력해야 탈퇴해요. */
@Composable
fun DeleteAccountScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    var checked by remember { mutableStateOf(false) }
    var wipeLocal by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.delete_failed)

    if (confirming) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            UiTopNav(onBack = { confirming = false })
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.delete_q), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Gap(8)
                Text(stringResource(R.string.delete_q_body, AccountRules.DELETE_CONFIRM), fontSize = 15.sp, color = MumchitColors.FgSecondary)
                Gap(16)
                OutlinedTextField(
                    typed, { new -> if (Typing.acceptChange(typed, new)) typed = new },
                    Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.delete_input)) }, singleLine = true,
                )
                Text(stringResource(R.string.no_paste), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                error?.let { Gap(8); Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
                Gap(24)
                UiButton(stringResource(R.string.delete_do), {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            repo.deleteAccount(typed)
                            if (wipeLocal) wipeDevice(context)
                            onDone()
                        } catch (e: ApiException) {
                            error = failed
                        } catch (_: Exception) {
                            error = failed
                        } finally {
                            busy = false
                        }
                    }
                }, enabled = AccountRules.deleteConfirmed(typed) && !busy, variant = ButtonVariant.CRITICAL)
                UiButton(stringResource(R.string.cancel), { confirming = false }, variant = ButtonVariant.GHOST, large = false)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiTopNav(onBack = onBack, title = stringResource(R.string.delete_account))
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.delete_title), fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                Gap(20)
                Text(stringResource(R.string.delete_gone), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                listOf(R.string.delete_gone1, R.string.delete_gone2, R.string.delete_gone3).forEach {
                    Text(stringResource(it), fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(top = 4.dp))
                }
                Gap(16)
                Text(stringResource(R.string.delete_stays), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.delete_stays_body), fontSize = 14.sp, color = MumchitColors.FgSecondary, modifier = Modifier.padding(top = 4.dp))
                Gap(16)
                UiCallout(stringResource(R.string.delete_sub_title), stringResource(R.string.delete_sub_body))
                Gap(16)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { wipeLocal = !wipeLocal }) { UiCheckbox(wipeLocal) }
                    Text(stringResource(R.string.delete_wipe), fontSize = 15.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { checked = !checked }) { UiCheckbox(checked) }
                    Text(stringResource(R.string.delete_checked), fontSize = 15.sp)
                }
            }
        }
        Column(Modifier.padding(16.dp)) {
            UiButton(stringResource(R.string.delete_do), { confirming = true }, enabled = checked, variant = ButtonVariant.CRITICAL)
            UiButton(stringResource(R.string.delete_stop), onBack, variant = ButtonVariant.GHOST, large = false)
        }
    }
}

/** 탈퇴하며 이 기기의 기록과 규칙도 지우기. 다음 실행은 온보딩부터예요. */
private suspend fun wipeDevice(context: Context) = withContext(Dispatchers.IO) {
    MumchitDatabase.get(context).clearAllTables()
    SettingsStore(context).clearAll()
}

/** DeleteDone: 탈퇴 완료 */
@Composable
fun DeleteDoneScreen(onHome: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(Mood.CALM, 170)
        Gap(16)
        Text(stringResource(R.string.done_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Gap(8)
        Text(stringResource(R.string.done_bubble), fontSize = 16.sp, color = MumchitColors.FgSecondary)
        Text(stringResource(R.string.done_body), fontSize = 15.sp, color = MumchitColors.FgSecondary)
        Gap(24)
        UiButton(stringResource(R.string.done_home), onHome)
        UiTextLink(stringResource(R.string.done_subs), {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        Gap(12)
        Text(stringResource(R.string.done_legal), fontSize = 12.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
    }
}
