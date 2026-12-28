package app.mumchit

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.lifecycleScope
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.SocialRepository
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import app.mumchit.feature.apps.AppAddScreen
import app.mumchit.feature.apps.AppRuleScreen
import app.mumchit.feature.apps.LoosenConfirmScreen
import app.mumchit.feature.apps.TimeWindowsScreen
import app.mumchit.feature.account.AccountInfoScreen
import app.mumchit.feature.account.AccountWork
import app.mumchit.feature.account.BackupScreen
import app.mumchit.feature.account.DataExportScreen
import app.mumchit.feature.account.DeleteAccountScreen
import app.mumchit.feature.account.DeleteDoneScreen
import app.mumchit.feature.account.Billing
import app.mumchit.feature.account.Push
import app.mumchit.feature.account.FriendsTab
import app.mumchit.feature.account.NicknameEditScreen
import app.mumchit.feature.account.PaywallScreen
import app.mumchit.feature.apps.KeepAppsScreen
import app.mumchit.core.data.AppLocale
import app.mumchit.core.data.AppVersion
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.Event
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Overflow
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.Gate
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import app.mumchit.feature.account.Referrer
import app.mumchit.feature.account.UnlockForAppScreen
import app.mumchit.feature.home.HomeScreen
import app.mumchit.feature.sentences.MySentencesScreen
import app.mumchit.feature.sentences.SentenceWriteScreen
import app.mumchit.feature.sentences.SentencesScreen
import app.mumchit.feature.settings.SettingsScreen
import app.mumchit.feature.home.RecordsScreen
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import app.mumchit.core.design.MumchitTheme
import app.mumchit.feature.onboarding.OnboardingFlow
import app.mumchit.feature.onboarding.missingRecommended
import app.mumchit.feature.onboarding.PermissionStatus
import app.mumchit.feature.onboarding.AccessSetupScreen
import app.mumchit.feature.onboarding.RecommendedPermissionsScreen
import app.mumchit.feature.onboarding.R as OnboardingR
import app.mumchit.feature.onboarding.AccessDisclosureScreen
import app.mumchit.engine.AccessibilitySettings
import app.mumchit.core.design.MumchitBottomNav
import app.mumchit.core.design.NavIcon
import app.mumchit.core.design.NavItem

class MainActivity : ComponentActivity() {
    /** 초대 링크로 열리면 올라가요. 친구 탭으로 옮겨요. */
    private val inviteSignal = mutableIntStateOf(0)
    /** 무엇을 눌러 앱이 열렸는지: icon, invite, push. 한 번 남기면 icon으로 돌아가요. */
    private var openedFrom = "icon"

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppLocale.configFor(newBase)?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 흰 배경에 맞춰 상태 표시줄 아이콘을 어둡게 해요.
        enableEdgeToEdge(SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        AccountWork.schedule(this)
        if (savedInstanceState == null) noteOpen(intent)
        handleInvite(intent)
        Referrer.check(this) { code -> Track.log(Event.INVITE_OPEN, "from" to "store"); savePendingInvite(code) }
        Billing.get(this).restore()
        // 언어를 바꾸면 이 화면을 새로 만들어요. 알림 이름과 서버에 둔 언어도 이때 맞춰요.
        Push.createChannels(applicationContext)
        lifecycleScope.launch { runCatching { AccountRepository.get(this@MainActivity).syncSettings() } }
        setContent { MumchitTheme { MumchitRoot(inviteSignal.intValue) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        noteOpen(intent)
        handleInvite(intent)
    }

    override fun onResume() {
        super.onResume()
        Track.open(openedFrom)
        openedFrom = "icon"
    }

    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        Track.leave()
        AccountWork.sendEvents(this)
    }

    private fun noteOpen(intent: Intent) {
        // 최근 앱 목록에서 다시 열면 예전에 누른 알림이나 링크가 그대로 와요.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val push = intent.getStringExtra(Push.EXTRA_TYPE)
        if (push != null) {
            openedFrom = "push"
            Track.log(Event.PUSH_OPEN, "type" to push)
        } else if (SocialRepository.codeFromLink(intent.data?.path) != null) {
            openedFrom = "invite"
            Track.log(Event.INVITE_OPEN, "from" to "link")
        }
    }

    private fun handleInvite(intent: Intent?) {
        val code = SocialRepository.codeFromLink(intent?.data?.path) ?: return
        savePendingInvite(code)
    }

    private fun savePendingInvite(code: String) {
        lifecycleScope.launch {
            AccountRepository.get(this@MainActivity).setPendingInvite(code)
            inviteSignal.intValue++
        }
    }
}

@Composable
private fun MumchitRoot(inviteSignal: Int) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    val settings by store.settings.collectAsState(initial = null as Settings?)
    val entitlements by remember { EntitlementRepository.get(context).current }.collectAsState()
    val db = remember { MumchitDatabase.get(context) }
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    var paywall by remember { mutableStateOf(false) }
    val s = settings ?: return Box(Modifier.fillMaxSize())
    val gate = Gate(entitlements)
    val appLimit = gate.limitOf(Feature.RESTRICTED_APPS)
    // 한도가 줄면(플러스 끝) 켜둔 내 문장 중 오래된 것부터 꺼요(overflow disable_oldest).
    LaunchedEffect(entitlements) {
        val sentences = db.sentences().observeAll().first()
        Overflow.sentencesToDisable(sentences, gate.limitOf(Feature.SENTENCES)).forEach { id ->
            sentences.firstOrNull { it.id == id }?.let { db.sentences().upsert(it.copy(enabled = false)) }
        }
    }
    val choosing = s.onboardingDone && appLimit != null && Overflow.needsAppChoice(apps, s.challengeApps, appLimit)
    LaunchedEffect(paywall, choosing) { if (paywall) Track.screen("Paywall") else if (choosing) Track.screen("PlusExpired") }
    when {
        paywall -> PaywallScreen(onBack = { paywall = false })
        !s.onboardingDone -> OnboardingFlow(onFinished = {}, onPaywall = { paywall = true }, invited = inviteSignal > 0)
        // 남길 앱을 고르기 전까지는 모든 앱이 그대로 멈칫해요(기능 명세 8장).
        appLimit != null && Overflow.needsAppChoice(apps, s.challengeApps, appLimit) -> KeepAppsScreen(appLimit, onPlus = { paywall = true })
        else -> MainTabs(inviteSignal)
    }
}

private enum class Tab(val route: String, @StringRes val label: Int, val icon: NavIcon) {
    Home("Main", R.string.tab_home, NavIcon.Home),
    Records("Records", R.string.tab_records, NavIcon.Records),
    Sentences("Sentences", R.string.tab_sentences, NavIcon.Sentences),
    Friends("FriendInvite", R.string.tab_friends, NavIcon.Friends),
}

@Composable
private fun MainTabs(inviteSignal: Int) {
    val nav = rememberNavController()
    LaunchedEffect(inviteSignal) {
        if (inviteSignal > 0) nav.navigate(Tab.Friends.route) { launchSingleTop = true }
    }
    val current = nav.currentBackStackEntryAsState().value?.destination?.route
    // 같이 탭의 화면은 탭이 직접 남겨요(TrackScreen).
    LaunchedEffect(current) { if (current != null && current != Tab.Friends.route) Track.screen(current) }
    // 같이 탭은 약관, 만들기, 동의 같은 화면을 탭 안에서 바꿔 보여줘요. 라우트로는 알 수 없어서 탭이 직접 알려요.
    var insideFriends by remember { mutableStateOf(false) }
    Scaffold(
        bottomBar = {
            // 탭 화면에서만 보여요. 설정처럼 한 단계 들어간 화면에서는 숨겨서 탭을 옮긴 것으로 헷갈리지 않게 해요.
            if (current in Tab.entries.map { it.route } && !(current == Tab.Friends.route && insideFriends)) MumchitBottomNav(Tab.entries.map { tab ->
                NavItem(tab.icon, stringResource(tab.label), selected = current == tab.route) {
                    nav.navigate(tab.route) {
                        popUpTo(Tab.Home.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            })
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.Home.route, modifier = Modifier.padding(padding)) {
            composable(Tab.Home.route) {
                val context = LocalContext.current
                HomeScreen(
                    // 접근성은 공개 안내에 다시 동의한 뒤에 설정으로 보내요(Play 접근성 정책).
                    onOpenAccessibility = { nav.navigate("AccessDisclosure") },
                    onApp = { pkg -> nav.navigate("AppRule/$pkg") },
                    onAddApp = { nav.navigate("AppAdd") },
                    onSettings = { nav.navigate("Settings") },
                    missingRecommended = { PermissionStatus.read(it).missingRecommended().size },
                    onPermissionsMore = { nav.navigate("PermissionMore") },
                    challengeCard = {
                        app.mumchit.feature.account.HomeChallengeCard(onOpen = {
                            nav.navigate(Tab.Friends.route) { popUpTo(Tab.Home.route) { saveState = true }; launchSingleTop = true; restoreState = true }
                        })
                    },
                )
            }
            composable(Tab.Records.route) {
                RecordsScreen(
                    onApp = { pkg -> nav.navigate("AppHistory/$pkg") },
                    together = {
                        app.mumchit.feature.account.RecordsTogether(onFriends = {
                            nav.navigate(Tab.Friends.route) { popUpTo(Tab.Home.route) { saveState = true }; launchSingleTop = true; restoreState = true }
                        })
                    },
                )
            }
            composable("AppHistory/{pkg}") { e ->
                app.mumchit.feature.home.AppHistoryScreen(e.arguments?.getString("pkg").orEmpty(), onBack = { nav.popBackStack() }, onPlus = { nav.navigate("Paywall") })
            }
            composable(Tab.Sentences.route) {
                SentencesScreen(
                    onAll = { nav.navigate("MySentences") },
                    onWrite = { nav.navigate("SentenceWrite") },
                    onPack = { pack -> nav.navigate("PackDetail/${pack.key}") },
                    onEdit = { id -> nav.navigate("SentenceEdit/$id") },
                )
            }
            composable("MySentences") {
                MySentencesScreen(onBack = { nav.popBackStack() }, onWrite = { nav.navigate("SentenceWrite") },
                    onEdit = { id -> nav.navigate("SentenceEdit/$id") })
            }
            composable("PackDetail/{pack}") { e ->
                val pack = app.mumchit.core.data.SentencePackId.of(e.arguments?.getString("pack")) ?: app.mumchit.core.data.SentencePackId.BASIC
                app.mumchit.feature.sentences.PackDetailScreen(pack, onBack = { nav.popBackStack() })
            }
            composable("SentenceWrite") { SentenceWriteScreen(id = null, onBack = { nav.popBackStack() }) }
            composable("SentenceEdit/{id}") { e -> SentenceWriteScreen(id = e.arguments?.getString("id"), onBack = { nav.popBackStack() }) }
            composable("AppRule/{pkg}") { e ->
                val pkg = e.arguments?.getString("pkg").orEmpty()
                AppRuleScreen(pkg, onBack = { nav.popBackStack() }, onWindows = { nav.navigate("TimeWindows/$pkg") },
                    onRemove = { nav.navigate("LoosenConfirm/$pkg") }, onUnlockRequest = { nav.navigate("UnlockRequest/$pkg") })
            }
            composable("UnlockRequest/{pkg}") { e -> UnlockForAppScreen(e.arguments?.getString("pkg").orEmpty(), onBack = { nav.popBackStack() }) }
            composable("TimeWindows/{pkg}") { e -> TimeWindowsScreen(e.arguments?.getString("pkg").orEmpty(), onBack = { nav.popBackStack() }) }
            composable("LoosenConfirm/{pkg}") { e ->
                LoosenConfirmScreen(e.arguments?.getString("pkg").orEmpty(), onBack = { nav.popBackStack() },
                    onDone = { nav.popBackStack(Tab.Home.route, inclusive = false) })
            }
            composable("AppAdd") {
                AppAddScreen(onBack = { nav.popBackStack() }, onRemove = { pkg -> nav.navigate("LoosenConfirm/$pkg") }, onPlus = { nav.navigate("Paywall") })
            }
            composable("Paywall") { PaywallScreen(onBack = { nav.popBackStack() }) }
            composable("Settings") {
                val context = LocalContext.current
                val version = remember { AppVersion.text(context) }
                SettingsScreen(
                    onBack = { nav.popBackStack() }, versionName = version, onPlus = {
                        // 구독 중이면 관리 화면, 아니면 안내 화면. 요금제 이름 대신 유효 기간으로 봐요.
                        val subscribed = app.mumchit.core.data.EntitlementRepository.get(context).current.value.validUntil != null
                        nav.navigate(if (subscribed) "SubscriptionManage" else "Paywall")
                    },
                    onAccount = { nav.navigate("AccountInfo") },
                    onLogin = { nav.navigate(Tab.Friends.route) { launchSingleTop = true } },
                    onBackup = { nav.navigate("Backup") },
                    onAccessibility = { nav.navigate("AccessDisclosure") },
                    onVisibility = { nav.navigate("Visibility") },
                    onTerms = { nav.navigate("TermsList") },
                    onSupport = { nav.navigate("Support") },
                    onVersion = { nav.navigate("VersionInfo") },
                    onBattery = { nav.navigate("BatteryGuide") },
                )
            }
            composable("Visibility") {
                val context = LocalContext.current
                // 도전 중(시작 대기, 진행 중)이면 "보여주지 않기"를 막아요.
                val inChallenge by androidx.compose.runtime.produceState(false) {
                    value = runCatching {
                        app.mumchit.core.account.ChallengeRepository.get(context).list().any { it.status == "waiting" || it.status == "active" }
                    }.getOrDefault(false)
                }
                app.mumchit.feature.settings.VisibilityScreen(onBack = { nav.popBackStack() }, inChallenge = inChallenge)
            }
            composable("SubscriptionManage") { app.mumchit.feature.account.SubscriptionManageScreen { nav.popBackStack() } }
            composable("TermsList") { app.mumchit.feature.settings.TermsListScreen { nav.popBackStack() } }
            composable("Support") { app.mumchit.feature.settings.SupportScreen({ nav.popBackStack() }, appVersion()) }
            composable("VersionInfo") { app.mumchit.feature.settings.VersionInfoScreen({ nav.popBackStack() }, appVersion()) }
            composable("BatteryGuide") { app.mumchit.feature.settings.BatteryGuideScreen { nav.popBackStack() } }
            composable("AccessDisclosure") {
                // 공개 안내와 켜는 방법을 한 화면에서 보여 주고, 켜지면 앞 화면으로 돌아가요.
                AccessSetupScreen(onBack = { nav.popBackStack() }, step = null) { nav.popBackStack() }
            }
            composable("PermissionMore") {
                RecommendedPermissionsScreen(
                    onBack = { nav.popBackStack() }, step = null, onDone = { nav.popBackStack() },
                    laterLabel = OnboardingR.string.later,
                    onBatteryGuide = { nav.navigate("BatteryGuide") },
                )
            }
            composable(Tab.Friends.route) {
                FriendsTab(onPlus = { nav.navigate("Paywall") }, onHome = { nav.popBackStack(Tab.Home.route, inclusive = false) },
                    onInside = { insideFriends = it })
            }
            composable("AccountInfo") {
                AccountInfoScreen(onBack = { nav.popBackStack() }, onNickname = { nav.navigate("NicknameEdit") }, onDelete = { nav.navigate("DeleteAccount") },
                    onLoggedOut = { nav.popBackStack() }, onExport = { nav.navigate("DataExport") }, onBackup = { nav.navigate("Backup") })
            }
            composable("NicknameEdit") { NicknameEditScreen(onBack = { nav.popBackStack() }) }
            composable("Backup") { BackupScreen(onBack = { nav.popBackStack() }) }
            composable("DataExport") { DataExportScreen(onBack = { nav.popBackStack() }) }
            composable("DeleteAccount") {
                DeleteAccountScreen(onBack = { nav.popBackStack() }, onDone = {
                    nav.navigate("DeleteDone") { popUpTo(Tab.Home.route) }
                })
            }
            composable("DeleteDone") { DeleteDoneScreen(onHome = { nav.popBackStack(Tab.Home.route, inclusive = false) }) }
        }
    }
}



@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember { AppVersion.text(context) }
}
