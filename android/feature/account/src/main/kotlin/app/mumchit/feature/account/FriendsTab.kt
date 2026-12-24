package app.mumchit.feature.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.AfterLogin
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.design.Gap
import kotlinx.coroutines.launch
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import io.github.jan.supabase.auth.status.SessionStatus

private sealed interface Sub {
    data class Create(val friends: List<app.mumchit.core.account.Friend>) : Sub
    data object Pick : Sub
    data class Open(val challenge: app.mumchit.core.account.Challenge) : Sub
}

private sealed interface Step {
    data object Start : Step
    data object Terms : Step
    data class Nickname(val consents: List<app.mumchit.core.account.Consent>) : Step
    data class Offer(val info: app.mumchit.core.account.BackupInfo) : Step
}

/** 친구 탭. 로그인 전이면 FriendStart부터 약관, 닉네임까지 이어서 보여줘요. 친구 화면은 5단계에서 채워요. */
@Composable
fun FriendsTab() {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val status by repo.sessionStatus.collectAsState()
    // 저장된 닉네임을 다 읽기 전에는 "없음"과 "아직 모름"을 구분해요. 모를 때 약관 화면으로 보내면 안 돼요.
    val nickState by androidx.compose.runtime.produceState<NickState>(NickState.Unknown, repo) {
        repo.nickname.collect { value = NickState.Known(it) }
    }
    val nickname = (nickState as? NickState.Known)?.value
    var step by remember { mutableStateOf<Step>(Step.Start) }
    var sub by remember { mutableStateOf<Sub?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val otherDevice by repo.otherDevice.collectAsState(initial = false)
    val scope = rememberCoroutineScope()

    /** 백업이 있고 이 기기에 기록이 하나도 없을 때만 백업 제안을 보여줘요(개발 스펙 8.1). */
    suspend fun next(result: AfterLogin): Step = when (result) {
        AfterLogin.NeedsProfile -> Step.Terms
        is AfterLogin.Ready -> {
            val empty = MumchitDatabase.get(context).attempts().total() == 0
            if (result.backup != null && empty) Step.Offer(result.backup!!) else Step.Start
        }
    }
    val taken = stringResource(R.string.nick_taken)
    val invalid = stringResource(R.string.nick_chars)
    val failed = stringResource(R.string.login_failed)

    val loggedIn = status is SessionStatus.Authenticated
    if (nickState is NickState.Unknown || status is SessionStatus.Initializing) {
        // 저장된 로그인 상태를 읽는 아주 짧은 순간. 아무 화면도 바꾸지 않고 기다려요.
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize())
        return
    }
    if (loggedIn && otherDevice && step == Step.Start) {
        OtherDeviceLoginScreen(
            onRelogin = { scope.launch { runCatching { step = next(repo.registerDevice()) } } },
            onOk = { scope.launch { repo.signOut(); repo.clearOtherDevice() } },
        )
        return
    }
    val pendingInvite by repo.pendingInvite.collectAsState(initial = null)
    if (loggedIn && nickname != null && step == Step.Start) {
        val code = pendingInvite
        val myId = remember(status) { ChallengeRepository.get(context).myId() }.orEmpty()
        val s = sub
        when {
            code != null -> InviteReceivedScreen(code) { scope.launch { repo.setPendingInvite(null) } }
            s is Sub.Pick -> ChallengeFriendPickScreen(onBack = { sub = null }, onNext = { sub = Sub.Create(it) }, onLink = { sub = Sub.Create(emptyList()) })
            s is Sub.Create -> ChallengeCreateScreen(s.friends, onBack = { sub = null }) { sub = null; refresh++ }
            s is Sub.Open && s.challenge.status == "sent" && s.challenge.me(myId)?.accept == "pending" ->
                ChallengeInviteScreen(s.challenge, myId, onBack = { sub = null }) { sub = null; refresh++ }
            s is Sub.Open -> ChallengeDetailScreen(s.challenge, myId, onBack = { sub = null },
                onCheer = { sub = null }, onAgain = { f -> sub = Sub.Create(listOf(f)) }, onChanged = { sub = null; refresh++ })
            else -> FriendsHomeScreen(onChallenge = { sub = Sub.Create(listOf(it)) }, onOpen = { sub = Sub.Open(it) }, refreshKey = refresh,
                onLinkChallenge = { sub = Sub.Create(emptyList()) }, onPickMany = { sub = Sub.Pick })
        }
        return
    }
    when (val s = step) {
        Step.Start -> if (loggedIn && nickname == null) {
            // 로그인은 했는데 프로필을 아직 만들지 않았어요(앱을 닫았다 연 경우).
            androidx.compose.runtime.LaunchedEffect(Unit) { step = Step.Terms }
        } else {
            FriendStartScreen { result -> scope.launch { step = next(result) } }
        }
        is Step.Offer -> BackupOfferScreen(s.info) { step = Step.Start }
        Step.Terms -> TermsAgreeScreen(onBack = { step = Step.Start }) { consents -> step = Step.Nickname(consents) }
        is Step.Nickname -> NicknameSetupScreen(onBack = { step = Step.Terms }) { name ->
            try {
                step = next(repo.setupProfile(name, s.consents))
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
        }
    }
}

private sealed interface NickState {
    data object Unknown : NickState
    data class Known(val value: String?) : NickState
}
