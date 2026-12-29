package app.mumchit.feature.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.AfterLogin
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.BackupInfo
import app.mumchit.core.account.Challenge
import app.mumchit.core.account.ChallengeRepository
import app.mumchit.core.account.Consent
import app.mumchit.core.account.Friend
import app.mumchit.core.account.GuardianTodo
import app.mumchit.core.account.InvitePreview
import app.mumchit.core.account.SocialRepository
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Track
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch

private sealed interface Sub {
    data class Create(val friend: Friend?) : Sub
    /** 사람 모으기. from은 "더 초대하기"를 누른 도전이에요. 끝나면 그 화면으로 돌아가요. */
    data class Room(val id: String, val from: Challenge? = null) : Sub
    data class Open(val challenge: Challenge) : Sub
    /** 나에게 온 보호자 동의 부탁 */
    data class Guardian(val ask: GuardianTodo) : Sub
}

private sealed interface Step {
    data object Start : Step
    data object Terms : Step
    data class Nickname(val consents: List<Consent>) : Step
    data class Offer(val info: BackupInfo) : Step
}

/**
 * 같이 탭. 로그인 전이면 FriendStart부터 약관, 닉네임까지 이어서 보여줘요.
 * 만 14세 미만은 로그인하기 전에 보호자 동의(GuardianFlow)를 먼저 받아요.
 *
 * onInside: 탭의 첫 화면에서 한 단계 들어가면 true, 돌아오면 false. 들어간 화면에서는 하단 탭을 숨겨요.
 */
@Composable
fun FriendsTab(onPlus: () -> Unit, onHome: () -> Unit, onInside: (Boolean) -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val status by repo.sessionStatus.collectAsState()
    // 저장된 닉네임을 다 읽기 전에는 "없음"과 "아직 모름"을 구분해요. 모를 때 약관 화면으로 보내면 안 돼요.
    val nickState by produceState<NickState>(NickState.Unknown, repo) {
        repo.nickname.collect { value = NickState.Known(it) }
    }
    val nickname = (nickState as? NickState.Known)?.value
    var step by remember { mutableStateOf<Step>(Step.Start) }
    var sub by remember { mutableStateOf<Sub?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    val otherDevice by repo.otherDevice.collectAsState(initial = false)
    val scope = rememberCoroutineScope()

    /** 백업이 있고 이 기기에 기록이 하나도 없을 때만 백업 제안을 보여줘요(개발 스펙 8.1). */
    suspend fun next(result: AfterLogin): Step = when (result) {
        AfterLogin.NeedsProfile -> Step.Terms
        is AfterLogin.Ready -> {
            // 로그인 전에 무료 공개로 시작했으면 계정에도 바로 이어 줘요.
            scope.launch { runCatching { app.mumchit.core.account.EntitlementSync.get(context).refresh() } }
            val empty = MumchitDatabase.get(context).attempts().total() == 0
            if (result.backup != null && empty) Step.Offer(result.backup!!) else Step.Start
        }
    }
    val taken = stringResource(R.string.nick_taken)
    val invalid = stringResource(R.string.nick_chars)
    val failed = stringResource(R.string.login_failed)
    val guardianNeeded = stringResource(R.string.err_guardian_needed)

    val loggedIn = status is SessionStatus.Authenticated
    if (nickState is NickState.Unknown || status is SessionStatus.Initializing) {
        // 저장된 로그인 상태를 읽는 아주 짧은 순간. 아무 화면도 바꾸지 않고 기다려요.
        Box(Modifier.fillMaxSize())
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
    // 로그인하기 전에 누가 초대했는지 보여준 초대. 로그인 창에 다녀와도 잊지 않게 저장해요.
    var seenInvite by rememberSaveable { mutableStateOf<String?>(null) }
    if (loggedIn && nickname != null && step == Step.Start) {
        val code = pendingInvite
        val myId = remember(status) { ChallengeRepository.get(context).myId() }.orEmpty()
        val s = sub
        val home: () -> Unit = { sub = null; refresh++ }
        if (code != null || s != null) Inside(onInside)
        BackHandler(code == null && s != null) { sub = (s as? Sub.Room)?.from?.let { Sub.Open(it) }; refresh++ }
        when {
            code != null -> InviteReceivedScreen(code, autoAccept = code == seenInvite,
                onDone = { name ->
                    notice = name?.let { context.getString(R.string.connected_with, it) }
                    refresh++
                    scope.launch { repo.setPendingInvite(null) }
                },
                onJoined = { id ->
                    runCatching { ChallengeRepository.get(context).list() }.getOrNull()?.firstOrNull { it.id == id }?.let { sub = Sub.Open(it) }
                    refresh++
                    repo.setPendingInvite(null)
                })
            s is Sub.Create -> ChallengeCreateScreen(s.friend, onBack = { sub = null }) { id -> sub = Sub.Room(id); refresh++ }
            s is Sub.Room -> ChallengeRoomScreen(s.id, myId, onDone = { sub = s.from?.let { Sub.Open(it) }; refresh++ }, onPlus = onPlus)
            s is Sub.Guardian -> GuardianConsentScreen(s.ask.id, s.ask.mailHint) { home() }
            s is Sub.Open && s.challenge.status == "sent" && s.challenge.me(myId)?.accept == "pending" -> {
                val c = s.challenge
                val repoC = ChallengeRepository.get(context)
                ChallengeInviteScreen(
                    JoinInfo(c.creator?.nickname.orEmpty(), c.creator?.app, c.creator?.appLabel.orEmpty(), c.days, c.criterion, c.bet, c.joined.size, c.dayRule?.nextStart(kotlin.time.Clock.System.now())),
                    onBack = home, onLater = { scope.launch { runCatching { repoC.respond(c.id, false, null, null, null) }; home() } },
                ) { app, label, goal, okBlocked ->
                    repoC.respond(c.id, true, app, label, goal, okBlocked)
                    sub = runCatching { repoC.list() }.getOrNull()?.firstOrNull { it.id == c.id }?.let { Sub.Open(it) }
                    refresh++
                }
            }
            s is Sub.Open && s.challenge.gathering && s.challenge.creatorId == myId ->
                ChallengeGatherScreen(s.challenge, myId, onBack = home, onInvite = { sub = Sub.Room(s.challenge.id, s.challenge) }, onChanged = home)
            s is Sub.Open && s.challenge.gathering -> ChallengeJoinedScreen(s.challenge, myId, onDone = home)
            s is Sub.Open -> ChallengeDetailScreen(s.challenge, myId, onBack = { sub = null },
                onCheer = { sub = null }, onAgain = { f -> sub = Sub.Create(f) }, onChanged = home)
            else -> FriendsHomeScreen(
                remember { FriendsHomeActions(onCreate = { sub = Sub.Create(it) }, onOpen = { sub = Sub.Open(it) }, onGuardian = { sub = Sub.Guardian(it) }) },
                refresh, notice,
            )
        }
        return
    }

    // 초대 링크로 왔으면 로그인하기 전에 누가 초대했는지 보여줘요. 못 불러와도 로그인은 그대로 할 수 있어요.
    val invite by produceState<InvitePreview?>(null, pendingInvite) {
        value = pendingInvite?.let { code -> runCatching { SocialRepository.get(context).preview(code) }.getOrNull() }?.takeIf { it.state != "closed" }
    }
    val inviter = invite?.inviterNickname
    val guardian by repo.guardianAsk.collectAsState(initial = null)
    // 아직 정하지 않았으면(null) 이 휴대폰에서 보호자에게 부탁한 기록이 있을 때만 이어서 보여줘요.
    var guardianOpen by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val asChild = guardianOpen ?: (guardian != null)
    // 나이가 어리다고 알려 주면 이용 기록을 지우고 더 남기지 않아요. 보호자 동의 화면도 남기지 않아요.
    LaunchedEffect(asChild) { if (asChild) Track.stopForChild() }
    // 로그인만 하고 가입을 마치지 않았으면 Start로 가도 약관으로 다시 와요. 그래서 약관에서 뒤로 가면 홈으로 나가요.
    val leaveTerms: () -> Unit = { step = Step.Start; if (loggedIn) onHome() }
    if (loggedIn || asChild || step != Step.Start) Inside(onInside)
    BackHandler(step == Step.Terms || step is Step.Nickname) { if (step is Step.Nickname) step = Step.Terms else leaveTerms() }
    when (val s = step) {
        Step.Start -> if (loggedIn && nickname == null) {
            // 로그인은 했는데 프로필을 아직 만들지 않았어요(앱을 닫았다 연 경우).
            LaunchedEffect(Unit) { step = Step.Terms }
        } else if (asChild && guardian == null && AppLanguage.of(context) == AppLanguage.ENGLISH) {
            // 보호자 동의 메일과 페이지는 한국어와 일본어만 있어요. 영어에서는 혼자 쓰는 기능을 안내해요.
            Under14Screen(onBack = { guardianOpen = false }, onAlone = onHome)
        } else if (asChild) {
            GuardianFlow(inviter, pendingInvite, onBack = { guardianOpen = false }, onAlone = onHome) { result ->
                seenInvite = pendingInvite.takeIf { inviter != null }
                guardianOpen = true
                scope.launch { step = next(result) }
            }
        } else {
            FriendStartScreen(inviter, onUnder14 = { guardianOpen = true }) { result ->
                seenInvite = pendingInvite.takeIf { inviter != null }
                scope.launch { step = next(result) }
            }
        }
        is Step.Offer -> BackupOfferScreen(s.info) { step = Step.Start }
        Step.Terms -> TermsAgreeScreen(onBack = leaveTerms, child = asChild && guardian != null, onUnder14 = {
            // 나이를 확인하기 전에 받은 로그인 정보는 바로 지우고, 보호자 동의부터 받아요.
            scope.launch {
                runCatching { repo.cancelSignup() }.onFailure { repo.signOut() }
                guardianOpen = true
                step = Step.Start
            }
        }) { consents -> step = Step.Nickname(consents) }
        is Step.Nickname -> NicknameSetupScreen(onBack = { step = Step.Terms }) { name ->
            try {
                val result = repo.setupProfile(name, s.consents, guardian.takeIf { asChild })
                guardianOpen = null
                step = next(result)
                null
            } catch (e: ApiException) {
                when (e.code) {
                    "NICKNAME_TAKEN" -> taken
                    "NICKNAME_INVALID" -> invalid
                    "GUARDIAN_REQUIRED" -> guardianNeeded
                    else -> failed
                }
            } catch (_: Exception) {
                failed
            }
        }
    }
}

/** 같이 탭 안의 화면을 이용 기록에 남겨요. 이름은 docs/screens.md와 같아요. */
@Composable
internal fun TrackScreen(name: String) {
    LaunchedEffect(name) { Track.screen(name) }
}

/** 이 자리가 그려지는 동안은 한 단계 들어간 화면이라고 알려요. */
@Composable
private fun Inside(onInside: (Boolean) -> Unit) {
    DisposableEffect(Unit) {
        onInside(true)
        onDispose { onInside(false) }
    }
}

private sealed interface NickState {
    data object Unknown : NickState
    data class Known(val value: String?) : NickState
}
