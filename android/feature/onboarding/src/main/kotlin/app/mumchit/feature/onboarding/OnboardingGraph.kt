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
    const val PERMISSION_MORE = "PermissionMore"
    const val ACCESS_DISCLOSURE = "AccessDisclosure"
    const val PERMISSION_SHEET = "PermissionSheet"
    const val APP_SELECT = "AppSelect"
    const val RULE_FIRST = "RuleFirst"
    const val METHOD_PICK = "MethodPick"
    const val PREVIEW = "Preview"
    const val DONE = "Done"

    /** 이어서 할 때 돌아갈 수 있는 단계. 안내 화면과 시트는 빼요. */
    val resumable = listOf(SPLASH, INTRO, GOAL, PERMISSION, PERMISSION_MORE, APP_SELECT, RULE_FIRST, METHOD_PICK, PREVIEW, DONE)
}

/** onBetaAgree가 있으면 베타 테스트 참여 약관에 아직 동의하지 않았어요. 언어를 고를 수 있는 첫 화면(Splash) 바로 다음에 물어봐요. */
@Composable
fun OnboardingFlow(onFinished: () -> Unit, onPaywall: () -> Unit, invited: Boolean = false, onBetaAgree: (() -> Unit)? = null) {
    val vm: OnboardingViewModel = viewModel()
    val draft by vm.draft.collectAsState()
    val d = draft ?: return Box(Modifier.fillMaxSize())
    val nav = rememberNavController()
    val start = d.route.takeIf { it in OnboardingRoutes.resumable } ?: OnboardingRoutes.SPLASH
    if (onBetaAgree != null && start != OnboardingRoutes.SPLASH) { BetaAgreeScreen(onBetaAgree); return }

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
            // 필수 권한(접근성) 하나만 받아요. 켜지면 권장 권한 화면으로 넘어가고, 뒤로 가도 이 화면으로 돌아오지 않아요.
            AccessSetupScreen(back, step = "2/5") {
                vm.update { it.copy(route = OnboardingRoutes.PERMISSION_MORE) }
                nav.navigate(OnboardingRoutes.PERMISSION_MORE) { popUpTo(OnboardingRoutes.PERMISSION) { inclusive = true } }
            }
        }
        composable(OnboardingRoutes.PERMISSION_MORE) {
            RecommendedPermissionsScreen(back, step = "2/5", onDone = { go(OnboardingRoutes.APP_SELECT) })
        }
        composable(OnboardingRoutes.PERMISSION_SHEET) { UsageGuideScreen(back) }
        composable(OnboardingRoutes.APP_SELECT) { AppSelectScreen(vm, d, back, onPaywall) { go(OnboardingRoutes.RULE_FIRST) } }
        composable(OnboardingRoutes.RULE_FIRST) { RuleFirstScreen(d, vm::update, back) { go(OnboardingRoutes.METHOD_PICK) } }
        composable(OnboardingRoutes.METHOD_PICK) { MethodPickScreen(d, vm::update, back) { go(OnboardingRoutes.PREVIEW) } }
        composable(OnboardingRoutes.PREVIEW) { PreviewScreen(d, back) { go(OnboardingRoutes.DONE) } }
        composable(OnboardingRoutes.DONE) { DoneScreen(d, invited) { vm.finish(onFinished) } }
    }
}
