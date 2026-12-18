package app.mumchit.feature.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

/** 온보딩 화면 순서. 이름은 docs/screens.md와 같아요. */
object OnboardingRoutes {
    const val SPLASH = "Splash"
    const val INTRO = "Intro"
    const val GOAL = "Goal"
    const val PERMISSION = "Permission"
    const val ACCESS_DISCLOSURE = "AccessDisclosure"
    const val PERMISSION_SHEET = "PermissionSheet"
    const val APP_SELECT = "AppSelect"
    const val RULE_FIRST = "RuleFirst"
    const val METHOD_PICK = "MethodPick"
    const val PREVIEW = "Preview"
    const val DONE = "Done"

    /** 이어서 할 때 돌아갈 수 있는 단계. 안내 화면과 시트는 빼요. */
    val resumable = listOf(SPLASH, INTRO, GOAL, PERMISSION, APP_SELECT, RULE_FIRST, METHOD_PICK, PREVIEW, DONE)
}

@Composable
fun OnboardingFlow(onFinished: () -> Unit, onPaywall: () -> Unit) {
    val vm: OnboardingViewModel = viewModel()
    val draft by vm.draft.collectAsState()
    val d = draft ?: return Box(Modifier.fillMaxSize())
    val nav = rememberNavController()
    val start = d.route.takeIf { it in OnboardingRoutes.resumable } ?: OnboardingRoutes.SPLASH

    fun go(route: String) {
        if (route in OnboardingRoutes.resumable) vm.update { it.copy(route = route) }
        nav.navigate(route)
    }
    val back: () -> Unit = { nav.popBackStack() }

    NavHost(nav, startDestination = start) {
        composable(OnboardingRoutes.SPLASH) { SplashScreen { go(OnboardingRoutes.INTRO) } }
        composable(OnboardingRoutes.INTRO) { IntroScreen { go(OnboardingRoutes.GOAL) } }
        composable(OnboardingRoutes.GOAL) { GoalScreen(d, vm::update, back) { go(OnboardingRoutes.PERMISSION) } }
        composable(OnboardingRoutes.PERMISSION) {
            PermissionScreen(back, onDisclosure = { go(OnboardingRoutes.ACCESS_DISCLOSURE) },
                onUsageGuide = { go(OnboardingRoutes.PERMISSION_SHEET) }) { go(OnboardingRoutes.APP_SELECT) }
        }
        composable(OnboardingRoutes.ACCESS_DISCLOSURE) {
            val context = androidx.compose.ui.platform.LocalContext.current
            AccessDisclosureScreen(onLater = back) {
                // 동의한 뒤에만 시스템 설정으로 보내요(Play 접근성 정책).
                context.startActivity(SettingsIntents.accessibility())
                nav.popBackStack()
            }
        }
        composable(OnboardingRoutes.PERMISSION_SHEET) { UsageGuideScreen(back) }
        composable(OnboardingRoutes.APP_SELECT) { AppSelectScreen(vm, d, back, onPaywall) { go(OnboardingRoutes.RULE_FIRST) } }
        composable(OnboardingRoutes.RULE_FIRST) { RuleFirstScreen(d, vm::update, back) { go(OnboardingRoutes.METHOD_PICK) } }
        composable(OnboardingRoutes.METHOD_PICK) { MethodPickScreen(d, vm::update, back) { go(OnboardingRoutes.PREVIEW) } }
        composable(OnboardingRoutes.PREVIEW) { PreviewScreen(d, back) { go(OnboardingRoutes.DONE) } }
        composable(OnboardingRoutes.DONE) { DoneScreen(d) { vm.finish(onFinished) } }
    }
}
