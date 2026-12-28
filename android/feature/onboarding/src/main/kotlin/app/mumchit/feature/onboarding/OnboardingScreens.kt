package app.mumchit.feature.onboarding

import android.content.ActivityNotFoundException
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mumchit.core.data.AppLocale
import app.mumchit.core.data.Event
import app.mumchit.core.data.InstalledApp
import app.mumchit.core.data.OnboardingDraft
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.TimeLimit
import app.mumchit.core.data.Track
import app.mumchit.core.model.Josa
import app.mumchit.core.design.BrandLogo
import app.mumchit.core.design.BottomArea
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.PermissionState
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiAppIcon
import app.mumchit.core.design.UiAppInitial
import app.mumchit.core.design.UiBubble
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiLanguageSheet
import app.mumchit.core.design.UiPageHeading
import app.mumchit.core.design.UiPermissionRow
import app.mumchit.core.design.UiSectionLabel
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiStepper
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiStepNumber
import app.mumchit.core.design.UiTopNav
import app.mumchit.engine.InterventionActivity
import app.mumchit.engine.Method
import app.mumchit.engine.durationText
import kotlinx.coroutines.launch

private val skyGradient = Brush.verticalGradient(listOf(MumchitColors.GradientTop, MumchitColors.GradientMid, MumchitColors.White))

@Composable
fun SplashScreen(onStart: () -> Unit) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    if (picking) UiLanguageSheet(AppLocale.chosen(context), AppLocale.names, onDismiss = { picking = false }) { picking = false; AppLocale.choose(context, it) }
    Column(Modifier.fillMaxSize().background(skyGradient), horizontalAlignment = Alignment.CenterHorizontally) {
        // 처음 켰는데 못 읽는 언어로 나온 사람은 설정까지 갈 수 없어요. 지구본과 언어 이름으로 여기서 바꿀 수 있게 해요.
        TextButton({ picking = true }, Modifier.align(Alignment.End).padding(horizontal = 4.dp, vertical = 4.dp)) {
            UiIcon(MIcon.Globe, MumchitColors.FgSecondary, size = 18.dp, contentDescription = stringResource(app.mumchit.core.design.R.string.language_row))
            Text(AppLocale.nameOf(context), Modifier.padding(start = 6.dp), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Mascot(Mood.CALM, 160)
                Gap(16)
                BrandLogo(stringResource(R.string.splash_title), scale = 2.2f)
                Gap(12)
                Text(stringResource(R.string.splash_sub), fontSize = 16.sp, color = MumchitColors.FgSecondary)
            }
        }
        BottomArea { UiButton(stringResource(R.string.start), onStart) }
    }
}

private data class IntroPage(val mood: Mood, val bubble: Int, val title: Int, val body: Int)

@Composable
fun IntroScreen(onDone: () -> Unit) {
    val pages = listOf(
        IntroPage(Mood.CALM, R.string.intro1_bubble, R.string.intro1_title, R.string.intro1_body),
        IntroPage(Mood.BREATHE, R.string.intro2_bubble, R.string.intro2_title, R.string.intro2_body),
        IntroPage(Mood.CHEER, R.string.intro3_bubble, R.string.intro3_title, R.string.intro3_body),
    )
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(skyGradient)) {
        UiTopNav(step = "${pager.currentPage + 1} / ${pages.size}", action = stringResource(R.string.skip), onAction = onDone)
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val p = pages[i]
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                UiBubble(stringResource(p.bubble))
                Gap(12)
                Mascot(p.mood, 180)
                Gap(24)
                Text(stringResource(p.title), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Gap(10)
                Text(stringResource(p.body), fontSize = 16.sp, lineHeight = 24.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
            }
        }
        BottomArea {
            val last = pager.currentPage == pages.lastIndex
            UiButton(stringResource(if (last) R.string.start else R.string.next), {
                if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            })
        }
    }
}

/** 목표 이유 키. 서버와 기록 요약에서 같은 키를 써요. */
private val GOALS = listOf(
    "sleep" to R.string.goal_sleep, "work" to R.string.goal_work, "morning" to R.string.goal_morning,
    "people" to R.string.goal_people, "less" to R.string.goal_less,
)

@Composable
fun GoalScreen(draft: OnboardingDraft, onChange: ((OnboardingDraft) -> OnboardingDraft) -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, step = "1/5")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiPageHeading(stringResource(R.string.goal_title), stringResource(R.string.goal_sub))
            Gap(8)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GOALS.forEach { (key, label) ->
                    val on = key in draft.goals
                    UiSelectCard(stringResource(label), onClick = {
                        onChange { d -> d.copy(goals = if (on) d.goals - key else d.goals + key) }
                    }, on = on, mode = SelectMode.CHECK)
                }
                Gap(8)
                UiCallout(null, stringResource(R.string.goal_note))
            }
        }
        BottomArea { UiButton(stringResource(R.string.next), onNext) }
    }
}


@Composable
fun AccessDisclosureScreen(onLater: () -> Unit, onAgree: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onLater, title = stringResource(R.string.disclosure_nav))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.disclosure_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Gap(12)
            Text(stringResource(R.string.disclosure_body), fontSize = 14.sp, lineHeight = 23.sp, color = MumchitColors.FgSecondary)
            Gap(20)
            UiCallout(stringResource(R.string.disclosure_not_title), stringResource(R.string.disclosure_not_body), icon = app.mumchit.core.design.MIcon.EyeOff)
            Gap(8)
            UiCallout(stringResource(R.string.disclosure_keep_title), stringResource(R.string.disclosure_keep_body), icon = app.mumchit.core.design.MIcon.Phone)
        }
        BottomArea {
            UiButton(stringResource(R.string.agree_continue), onAgree)
            UiButton(stringResource(R.string.later), onLater, variant = ButtonVariant.GHOST, large = false)
        }
    }
}

@Composable
fun UsageGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.usage_guide_title))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.usage_guide_sub), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(16)
            listOf(R.string.usage_step1, R.string.usage_step2, R.string.usage_step3).forEachIndexed { i, s ->
                Row(Modifier.padding(vertical = 8.dp)) {
                    UiStepNumber(i + 1)
                    Text(stringResource(s), fontSize = 14.sp)
                }
            }
            Gap(8)
            UiCallout(null, stringResource(R.string.usage_guide_note))
        }
        BottomArea {
            UiButton(stringResource(R.string.go_settings), {
                try { context.startActivity(SettingsIntents.usage(context)) } catch (_: ActivityNotFoundException) {
                    context.startActivity(SettingsIntents.usageFallback())
                }
                onBack()
            })
        }
    }
}

@Composable
fun AppSelectScreen(
    vm: OnboardingViewModel,
    draft: OnboardingDraft,
    onBack: () -> Unit,
    onPaywall: () -> Unit,
    onNext: () -> Unit,
) {
    LaunchedEffect(Unit) { vm.loadApps() }
    val apps by vm.apps.collectAsState()
    val limit = remember { vm.appLimit() }
    var query by remember { mutableStateOf("") }
    val selected = draft.apps.map { it.pkg }.toSet()

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, step = "3/5")
        UiPageHeading(
            stringResource(R.string.app_select_title),
            if (limit != null) stringResource(R.string.app_select_sub_limit, limit) else stringResource(R.string.app_select_sub),
        )
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text(stringResource(R.string.search_app)) }, singleLine = true)
        Gap(8)
        val list = apps
        if (list == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.loading)) }
        } else {
            val shown = list.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (shown.isEmpty()) item { Text(stringResource(R.string.search_empty), color = MumchitColors.FgTertiary, modifier = Modifier.padding(16.dp)) }
                items(shown, key = { it.pkg }) { app ->
                    AppRow(app, on = app.pkg in selected,
                        disabled = AppSelection.isDisabled(app.pkg in selected, selected.size, limit),
                        onClick = { vm.toggleApp(app) })
                }
            }
        }
        BottomArea {
            if (limit != null && !AppSelection.canSelectMore(selected.size, limit)) {
                UiTextLink(stringResource(R.string.app_select_plus, limit), onPaywall)
            }
            UiButton(
                if (selected.isEmpty()) stringResource(R.string.app_select_none) else stringResource(R.string.app_select_done, selected.size),
                onNext, enabled = selected.isNotEmpty(),
            )
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, on: Boolean, disabled: Boolean, onClick: () -> Unit) {
    val avg = app.dailyAvgMinutes?.let { m ->
        if (m >= 60) stringResource(R.string.avg_hm, m / 60, m % 60) else stringResource(R.string.avg_m, m)
    }
    UiSelectCard(app.label, onClick, detail = avg, on = on, mode = SelectMode.CHECK, disabled = disabled,
        leading = { UiAppIcon(app.pkg, app.label) })
}

@Composable
fun RuleFirstScreen(draft: OnboardingDraft, onChange: ((OnboardingDraft) -> OnboardingDraft) -> Unit, onBack: () -> Unit, canUseTime: Boolean = true, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, step = "4/5")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiPageHeading(stringResource(R.string.rule_title), stringResource(R.string.rule_sub, draft.apps.size))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UiSelectCard(stringResource(R.string.rule_every), { onChange { it.copy(rule = RestrictedAppEntity.RULE_EVERY) } },
                    detail = stringResource(R.string.rule_every_detail), on = draft.rule == RestrictedAppEntity.RULE_EVERY)
                UiSelectCard(stringResource(R.string.rule_n), { onChange { it.copy(rule = RestrictedAppEntity.RULE_N_FREE) } },
                    detail = stringResource(R.string.rule_n_detail), on = draft.rule == RestrictedAppEntity.RULE_N_FREE)
                if (canUseTime) {
                    UiSelectCard(stringResource(R.string.rule_time), { onChange { it.copy(rule = RestrictedAppEntity.RULE_TIME) } },
                        detail = stringResource(R.string.rule_time_detail), on = draft.rule == RestrictedAppEntity.RULE_TIME)
                }
                if (draft.rule == RestrictedAppEntity.RULE_TIME) {
                    UiStepper(stringResource(R.string.rule_time_n), draft.timeMin, { n -> onChange { it.copy(timeMin = n) } }, TimeLimit.MIN_MIN, TimeLimit.MAX_MIN,
                        step = TimeLimit.STEP_MIN, text = LocalContext.current.durationText(draft.timeMin))
                }
                if (draft.rule == RestrictedAppEntity.RULE_N_FREE) {
                    UiStepper(stringResource(R.string.rule_free_count), draft.freeN, { n -> onChange { it.copy(freeN = n) } }, min = 1, max = 10)
                    Text(stringResource(R.string.rule_goal_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                }
                Gap(4)
                UiCallout(null, stringResource(R.string.rule_tip), brand = true)
            }
        }
        BottomArea { UiButton(stringResource(R.string.next), onNext) }
    }
}

@Composable
fun MethodPickScreen(draft: OnboardingDraft, onChange: ((OnboardingDraft) -> OnboardingDraft) -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, step = "5/5")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiPageHeading(stringResource(R.string.method_title), stringResource(R.string.method_sub))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // 둘 중 하나는 꼭 남아 있어야 해요.
                UiSelectCard(stringResource(R.string.method_typing), {
                    onChange { d -> if (d.typing && !d.meditation) d else d.copy(typing = !d.typing) }
                }, detail = stringResource(R.string.method_typing_detail), meta = stringResource(R.string.method_typing_meta),
                    on = draft.typing, mode = SelectMode.CHECK)
                UiSelectCard(stringResource(R.string.method_meditation), {
                    onChange { d -> if (d.meditation && !d.typing) d else d.copy(meditation = !d.meditation) }
                }, detail = stringResource(R.string.method_meditation_detail), meta = stringResource(R.string.method_meditation_meta),
                    on = draft.meditation, mode = SelectMode.CHECK)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.method_escalate), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.method_escalate_detail), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                    }
                    Switch(draft.escalate, { v -> onChange { it.copy(escalate = v) } })
                }
            }
        }
        BottomArea { UiButton(stringResource(R.string.next), onNext) }
    }
}

@Composable
fun PreviewScreen(draft: OnboardingDraft, onBack: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val first = draft.apps.firstOrNull()
    val label = first?.label ?: stringResource(R.string.preview_default_app)
    Column(Modifier.fillMaxSize().background(skyGradient)) {
        UiTopNav(onBack = onBack, action = stringResource(R.string.skip), onAction = { Track.log(Event.ONBOARDING_PREVIEW, "tried" to false); onNext() })
        Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            UiBubble(stringResource(R.string.preview_bubble, Josa.eulReul(label)))
            Gap(12)
            Mascot(Mood.STOP, 180)
            Gap(16)
            Text(stringResource(R.string.preview_note), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        }
        BottomArea {
            UiButton(stringResource(R.string.preview_try), {
                val method = if (draft.typing) Method.TYPING else Method.MEDITATION
                Track.log(Event.ONBOARDING_PREVIEW, "tried" to true)
                context.startActivity(InterventionActivity.preview(context, first?.pkg ?: "preview", label, method))
                onNext()
            })
        }
    }
}

@Composable
fun DoneScreen(draft: OnboardingDraft, invited: Boolean = false, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().background(skyGradient)) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Mascot(Mood.CHEER2, 160)
            Gap(16)
            // DoneInvited: 초대 링크로 들어왔으면 친구의 도전을 받으러 간다고 알려요.
            Text(stringResource(R.string.done_title), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Gap(8)
            Text(stringResource(if (invited) R.string.done_body_invited else R.string.done_body), fontSize = 16.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
            Gap(20)
            draft.apps.forEach { a ->
                UiSelectCard(a.label, {}, detail = when (draft.rule) {
                    RestrictedAppEntity.RULE_EVERY -> stringResource(R.string.rule_every)
                    RestrictedAppEntity.RULE_TIME -> stringResource(R.string.done_rule_time, LocalContext.current.durationText(draft.timeMin))
                    else -> stringResource(R.string.done_rule_n, draft.freeN)
                }, mode = SelectMode.NONE, leading = { UiAppInitial(a.label) },
                    modifier = Modifier.padding(vertical = 3.dp))
            }
        }
        BottomArea { UiButton(stringResource(if (invited) R.string.start_invited else R.string.start), onStart) }
    }
}
