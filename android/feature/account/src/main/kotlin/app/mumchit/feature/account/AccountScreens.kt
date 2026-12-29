package app.mumchit.feature.account

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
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
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.Event
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.LegalDoc
import app.mumchit.core.design.LegalDocScreen
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SceneSky
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiCheckbox
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiStepNumber
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.design.sceneSky
import app.mumchit.engine.CopyTextField
import app.mumchit.engine.Typing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/**
 * FriendStart: 같이 줄이기 시작(로그인). 같이 줄일 때만 로그인해요.
 * 초대 링크로 왔으면 누가 초대했는지 먼저 보여줘요. 나이는 여기서 묻지 않고, 만 14세 미만만 아래 작은 글자를 눌러요.
 */
@Composable
fun FriendStartScreen(inviter: String?, onUnder14: () -> Unit, onResult: (AfterLogin) -> Unit) {
    TrackScreen("FriendStart")
    var review by remember { mutableStateOf(false) }
    if (review) ReviewLoginDialog({ review = false }) { review = false; onResult(it) }
    Column(Modifier.fillMaxSize().sceneSky(SceneSky.DAY, fade = true).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(24)
        // 길게 누르면 앱 심사자 로그인이 나와요. 이용자에게는 필요 없어서 따로 안내하지 않아요(docs/setup.md).
        WelcomeScene(Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { review = true }) }, bleed = 16.dp)
        Gap(16)
        Text(if (inviter != null) stringResource(R.string.invite_kakao_title, inviter) else stringResource(R.string.start_title),
            fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Gap(8)
        Text(stringResource(R.string.start_body), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
        Gap(24)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(R.string.point1, R.string.point2, R.string.point3).forEachIndexed { i, res ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    UiStepNumber(i + 1)
                    Text(stringResource(res), fontSize = 14.sp)
                }
            }
        }
        Gap(32)
        LoginButtons(onResult)
        Gap(12)
        Text(stringResource(R.string.login_only_friends), fontSize = 13.sp, color = MumchitColors.FgTertiary)
        UiTextLink(stringResource(R.string.under14_link), onUnder14)
        Gap(24)
    }
}

/** 앱 심사자 전용 로그인. 비밀번호는 저장하지 않고, 이용 기록에도 남기지 않아요. */
@Composable
private fun ReviewLoginDialog(onDismiss: () -> Unit, onResult: (AfterLogin) -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    var id by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.review_login)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(id, { id = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.review_id)) })
                OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.review_password)) },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (failed) Text(stringResource(R.string.login_failed), fontSize = 13.sp, color = MumchitColors.CriticalText)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && id.isNotBlank() && password.isNotBlank(), onClick = {
                busy = true
                failed = false
                scope.launch {
                    try {
                        onResult(repo.signInForReview(id, password))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }) { Text(stringResource(R.string.review_submit)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        containerColor = MumchitColors.White,
    )
}

/**
 * 로그인 버튼 모음. 한국어 화면은 카카오를, 다른 언어는 Google을 크게 두고 나머지는 구분선 아래에 둬요.
 * FriendStart와 GuardianReady가 같이 써요.
 */
@Composable
internal fun LoginButtons(onResult: (AfterLogin) -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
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
                Track.log(Event.LOGIN, "provider" to provider.name.lowercase(), "result" to "ok")
                onResult(result)
            } catch (_: LoginCanceled) {
                Track.log(Event.LOGIN, "provider" to provider.name.lowercase(), "result" to "canceled")
                // 창을 닫았으면 아무 말도 하지 않아요.
            } catch (e: Exception) {
                Track.log(Event.LOGIN, "provider" to provider.name.lowercase(), "result" to "failed")
                // 테스트 중 원인을 알 수 있게 오류 종류를 작게 덧붙여요. 토큰이나 개인정보는 들어 있지 않아요.
                error = failed + "\n(" + (e::class.simpleName ?: "Error") + (e.message?.let { ": " + it.take(80) } ?: "") + ")" +
                    // 카카오 키 해시가 등록되지 않았으면 이 기기에 깔린 앱의 실제 값을 보여 줘요(공개 값이에요).
                    (if (e.message?.contains("keyHash", ignoreCase = true) == true)
                        "\nkeyHash: " + runCatching { com.kakao.sdk.common.util.Utility.getKeyHash(context) }.getOrDefault("?") else "")
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val korean = AppLanguage.isKorean(context)
        if (korean) ProviderButton(stringResource(R.string.kakao), BrandMark.KAKAO, AccountConfig.kakaoReady, busy) { login(LoginProvider.KAKAO) }
        else ProviderButton(stringResource(R.string.google), BrandMark.GOOGLE, AccountConfig.googleReady, busy) { login(LoginProvider.GOOGLE) }
        Gap(16)
        // 디자인 캔버스 FriendStart: 다른 방법은 구분선 아래 둥근 버튼으로 둬요.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(MumchitColors.Line))
            Text(stringResource(R.string.other_ways), Modifier.padding(horizontal = 10.dp), fontSize = 12.sp, color = MumchitColors.FgTertiary)
            Box(Modifier.weight(1f).height(1.dp).background(MumchitColors.Line))
        }
        Gap(12)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!korean) RoundProvider(stringResource(R.string.kakao), BrandMark.KAKAO, AccountConfig.kakaoReady && !busy) { login(LoginProvider.KAKAO) }
            RoundProvider(stringResource(R.string.naver), BrandMark.NAVER, AccountConfig.naverReady && !busy) { login(LoginProvider.NAVER) }
            if (korean) RoundProvider(stringResource(R.string.google), BrandMark.GOOGLE, AccountConfig.googleReady && !busy) { login(LoginProvider.GOOGLE) }
        }
        error?.let { Gap(8); androidx.compose.foundation.text.selection.SelectionContainer { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText, textAlign = TextAlign.Center) } }
        if (!AccountConfig.serverReady) {
            Gap(12)
            Text(stringResource(R.string.not_ready), fontSize = 13.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ProviderButton(label: String, mark: BrandMark, ready: Boolean, busy: Boolean, onClick: () -> Unit) {
    val kakao = mark == BrandMark.KAKAO
    Button(
        onClick = onClick,
        enabled = ready && !busy,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (kakao) MumchitColors.Kakao else MumchitColors.White,
            contentColor = if (kakao) Color(0xFF191919) else MumchitColors.Fg,
        ),
        border = if (kakao) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0x23000F33)),
    ) {
        Icon(remember(mark) { mark.vector() }, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        // "준비 중"이 붙어 길어지면 두 줄로 잘리지 않게 글자를 줄여요
        Text(if (ready) label else stringResource(R.string.provider_not_ready, label), fontSize = if (ready) 18.sp else 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** 로그인 공급자 로고. 디자인 캔버스 FriendStart의 경로 그대로예요. */
internal enum class BrandMark(val viewport: Float, val paths: List<Pair<Long, String>>) {
    KAKAO(24f, listOf(0xFF191919 to "M12 4C7 4 3 7.1 3 11c0 2.5 1.6 4.6 4.1 5.9L6.2 20.3c-.1.3.3.6.6.4l4-2.7c.4 0 .8.1 1.2.1 5 0 9-3.1 9-7S17 4 12 4z")),
    NAVER(20f, listOf(0xFFFFFFFF to "M13.6 10.7 6.1 0H0v20h6.4V9.3L13.9 20H20V0h-6.4z")),
    GOOGLE(48f, listOf(
        0xFFEA4335 to "M24 9.5c3.5 0 6.6 1.2 9.1 3.6l6.8-6.8C35.8 2.4 30.3 0 24 0 14.6 0 6.6 5.4 2.6 13.3l7.9 6.1C12.4 13.7 17.7 9.5 24 9.5z",
        0xFF4285F4 to "M46.1 24.5c0-1.6-.1-3.1-.4-4.5H24v9h12.4c-.5 2.9-2.2 5.3-4.6 6.9l7.4 5.7c4.3-4 6.9-9.9 6.9-17.1z",
        0xFFFBBC05 to "M10.5 28.6c-.5-1.4-.8-3-.8-4.6s.3-3.2.8-4.6l-7.9-6.1C1 16.6 0 20.2 0 24s1 7.4 2.6 10.7l7.9-6.1z",
        0xFF34A853 to "M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.4-5.7c-2.1 1.4-4.8 2.3-8.5 2.3-6.3 0-11.6-4.2-13.5-10l-7.9 6.1C6.6 42.6 14.6 48 24 48z",
    ));

    fun vector(): androidx.compose.ui.graphics.vector.ImageVector =
        androidx.compose.ui.graphics.vector.ImageVector.Builder(
            defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = viewport, viewportHeight = viewport,
        ).apply {
            paths.forEach { (color, d) ->
                addPath(
                    pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toNodes(),
                    fill = androidx.compose.ui.graphics.SolidColor(Color(color)),
                )
            }
        }.build()
}

/** 다른 방법으로 시작하기: 48dp 원형 버튼. 글자 대신 로고만 보여서 이름은 설명으로 읽어 줘요. */
@Composable
private fun RoundProvider(label: String, mark: BrandMark, enabled: Boolean, onClick: () -> Unit) {
    val naver = mark == BrandMark.NAVER
    // 로고는 한 번만 만들어 두고, 눌리지 않을 때도 그래픽 레이어(alpha) 없이 색만 옅게 해요.
    // 레이어를 쓰면 일부 기기에서 로그인 창을 오가는 사이 원이 통째로 안 그려지는 일이 있었어요.
    val vector = androidx.compose.runtime.remember(mark) { mark.vector() }
    val dim = if (enabled) 1f else 0.4f
    Box(
        Modifier.size(48.dp)
            .background(when (mark) {
                BrandMark.NAVER -> Color(0xFF03C75A).copy(alpha = dim)
                BrandMark.KAKAO -> MumchitColors.Kakao.copy(alpha = dim)
                BrandMark.GOOGLE -> MumchitColors.White
            }, androidx.compose.foundation.shape.CircleShape)
            .then(if (mark != BrandMark.GOOGLE) Modifier else Modifier.border(1.dp, Color(0x23000F33), androidx.compose.foundation.shape.CircleShape))
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(enabled = enabled, onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(vector, contentDescription = null, tint = if (naver) Color.White.copy(alpha = if (enabled) 1f else 0.8f) else Color.Unspecified,
            modifier = Modifier.size(if (naver) 18.dp else 20.dp))
    }
}

/**
 * TermsAgree: 친구와 도전을 쓰기 전에 확인할 내용.
 * 동의를 받는 건 나이 확인, 이용약관, 선택 항목뿐이에요. 개인정보는 서비스에 꼭 필요한 만큼만 처리해서
 * 동의 대신 안내로 보여 줘요(개인정보 보호법 제15조 제1항 제4호, 2023년 개정).
 * 약관과 방침은 앱 안에서 바로 열려요.
 * child: 보호자가 이미 동의한 만 14세 미만이에요. 나이 확인과 광고성 알림 항목이 없어요.
 */
@Composable
fun TermsAgreeScreen(onBack: () -> Unit, child: Boolean, onUnder14: () -> Unit, onAgree: (List<Consent>) -> Unit) {
    TrackScreen("TermsAgree")
    val context = LocalContext.current
    var marketing by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<LegalDoc?>(null) }
    viewing?.let { LegalDocScreen(it) { viewing = null }; return }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.consent_title), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp)
            Gap(8)
            Text(stringResource(R.string.terms_sub), fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary)
            Gap(24)
            // 개인정보 안내: 동의 체크 없이 읽기만 해요
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.Gray50).padding(16.dp)) {
                Text(stringResource(R.string.privacy_head), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Gap(12)
                PrivacyLine(stringResource(R.string.privacy_what_k), stringResource(R.string.privacy_what_v))
                PrivacyLine(stringResource(R.string.privacy_why_k), stringResource(R.string.privacy_why_v))
                PrivacyLine(stringResource(R.string.privacy_keep_k), stringResource(R.string.privacy_keep_v))
                Gap(4)
                Text(stringResource(R.string.privacy_not), fontSize = 13.sp, lineHeight = 20.sp, color = MumchitColors.FgTertiary)
                Gap(4)
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { viewing = LegalDoc.Privacy }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.privacy_more), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MumchitColors.SkyText)
                    app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.ChevronRight, MumchitColors.SkyText, size = 16.dp)
                }
            }
            Gap(24)
            // 필수 항목: 체크박스 없이 목록으로 보여 주고, 아래 버튼 한 번으로 동의해요
            Text(stringResource(R.string.terms_required_head), fontSize = 14.sp, color = MumchitColors.FgTertiary)
            Gap(4)
            if (!child) RequiredRow(stringResource(R.string.term_age), stringResource(R.string.term_age_no), wholeRow = false, onUnder14)
            RequiredRow(stringResource(R.string.term_service), stringResource(R.string.terms_view)) { viewing = LegalDoc.Terms }
            if (!child) {
                Gap(16)
                // 선택 항목: 줄 전체를 눌러 켜고 꺼요. 기본은 꺼져 있어요(광고성 정보는 직접 동의해야 해요).
                Text(stringResource(R.string.terms_optional_head), fontSize = 14.sp, color = MumchitColors.FgTertiary)
                Gap(4)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { marketing = !marketing }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(end = 12.dp)) { UiCheckbox(marketing) }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.term_marketing), fontSize = 15.sp)
                    }
                }
            }
            Gap(16)
        }
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(if (child) R.string.terms_button_note_child else R.string.terms_button_note), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgTertiary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Gap(10)
            UiButton(stringResource(R.string.terms_next), {
                val v = AccountRepository.TERMS_VERSION
                // privacy_notice: 개인정보 안내를 보여 준 기록이에요(동의가 아니에요)
                val must = listOf(Consent("terms", v, true), Consent("privacy_notice", v, true))
                onAgree(if (child) must else must + Consent(if (AppLanguage.isJapanese(context)) "age16" else "age14", v, true) + Consent("marketing", v, marketing))
            })
        }
    }
}

@Composable
private fun RequiredRow(label: String, action: String, wholeRow: Boolean = true, onAction: () -> Unit) {
    // "아니에요"는 가입을 멈추는 버튼이라, 체크하려고 줄을 누른 사람이 잘못 누르지 않게 그 글자만 눌려요.
    val tap = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onAction)
    Row(Modifier.fillMaxWidth().then(if (wholeRow) tap else Modifier), verticalAlignment = Alignment.CenterVertically) {
        app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.Check, MumchitColors.SkyText, size = 20.dp)
        Text(label, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
        Row((if (wholeRow) Modifier else tap).padding(start = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(action, fontSize = 13.sp, color = MumchitColors.FgTertiary)
            app.mumchit.core.design.UiIcon(app.mumchit.core.design.MIcon.ChevronRight, MumchitColors.FgTertiary, size = 18.dp)
        }
    }
}

@Composable
internal fun PrivacyLine(key: String, value: String, keyWidth: Int = 64) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(key, fontSize = 14.sp, lineHeight = 21.sp, color = MumchitColors.FgTertiary, modifier = Modifier.width(keyWidth.dp))
        Text(value, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
    }
}

/** NicknameSetup, NicknameError: 닉네임 정하기. 서버가 정한 겹치지 않는 닉네임을 미리 채워요(기능 명세 7.1). */
@Composable
fun NicknameSetupScreen(onBack: () -> Unit, onSubmit: suspend (String) -> String?) {
    TrackScreen("NicknameSetup")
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
        UiTopNav(onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp)
                if (lead != null) {
                    Gap(6)
                    Text(lead, fontSize = 14.sp, color = MumchitColors.FgSecondary)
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
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.account_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            provider?.let {
                Text(stringResource(R.string.logged_in_with, stringResource(providerName(it))), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            UiListRow(stringResource(R.string.visible_name), value = nickname ?: "", onClick = onNickname)
            UiListRow(stringResource(R.string.backup_title), onClick = onBackup)
            UiListRow(stringResource(R.string.export_title), stringResource(R.string.export_row_detail), onClick = onExport)
            UiListRow(stringResource(R.string.logout), stringResource(R.string.logout_detail), onClick = { confirmLogout = true })
            UiListRow(stringResource(R.string.delete_account), onClick = onDelete)
            Text(stringResource(R.string.account_note), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(16.dp))
        }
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
    var typed by remember { mutableStateOf(TextFieldValue()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.delete_failed)
    val phrase = stringResource(R.string.delete_phrase)

    if (confirming) {
        Column(Modifier.fillMaxSize()) {
            UiTopNav(onBack = { confirming = false })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(stringResource(R.string.delete_q), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Gap(8)
                    Text(stringResource(R.string.delete_q_body, phrase), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                    Gap(16)
                    CopyTextField(phrase, typed, { typed = it }, label = stringResource(R.string.delete_input), singleLine = true)
                    Text(stringResource(R.string.no_paste), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                    error?.let { Gap(8); androidx.compose.foundation.text.selection.SelectionContainer { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText, textAlign = TextAlign.Center) } }
                    Gap(24)
                    UiButton(stringResource(R.string.delete_do), {
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                repo.deleteAccount()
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
                    }, enabled = Typing.isDone(phrase, typed.text) && !busy, variant = ButtonVariant.CRITICAL)
                    UiButton(stringResource(R.string.cancel), { confirming = false }, variant = ButtonVariant.GHOST, large = false)
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.delete_account))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.delete_title), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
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
                    Text(stringResource(R.string.delete_wipe), fontSize = 14.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { checked = !checked }) { UiCheckbox(checked) }
                    Text(stringResource(R.string.delete_checked), fontSize = 14.sp)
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
    Track.reset()
    app.mumchit.core.account.EntitlementSync.get(context).forgetOpen()
    AccountWork.sendEvents(context)
}

/** DeleteDone: 탈퇴 완료 */
@Composable
fun DeleteDoneScreen(onHome: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(Mood.CALM, 170)
        Gap(16)
        Text(stringResource(R.string.delete_done_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Gap(8)
        Text(stringResource(R.string.done_bubble), fontSize = 16.sp, color = MumchitColors.FgSecondary)
        Text(stringResource(R.string.delete_done_body), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Gap(24)
        UiButton(stringResource(R.string.done_home), onHome)
        UiTextLink(stringResource(R.string.done_subs), {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        Gap(12)
        Text(stringResource(R.string.done_legal), fontSize = 12.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
    }
}
