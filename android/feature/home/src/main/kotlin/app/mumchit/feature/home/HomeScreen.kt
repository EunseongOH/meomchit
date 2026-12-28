package app.mumchit.feature.home

import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.Event
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.UiIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import app.mumchit.core.design.BrandLogo
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiAppIcon
import app.mumchit.core.design.UiAppInitial
import app.mumchit.core.design.UiBubble
import app.mumchit.core.design.UiButton
import app.mumchit.engine.AccessibilityStatus
import app.mumchit.engine.AccessibilitySettings
import app.mumchit.engine.EngineRuntime
import app.mumchit.engine.TypeToConfirm
import app.mumchit.engine.durationText
import java.util.Date

private val sky = Brush.verticalGradient(listOf(MumchitColors.GradientTop, MumchitColors.GradientMid, MumchitColors.White))

/** 홈. 캔버스의 Main, MainFirstDay, MainPermOff, MainPaused 상태를 한 화면에서 보여줘요. */
@Composable
fun HomeScreen(
    onOpenAccessibility: () -> Unit,
    onApp: (String) -> Unit,
    onAddApp: () -> Unit,
    onSettings: () -> Unit,
    missingRecommended: (android.content.Context) -> Int = { 0 },
    onPermissionsMore: () -> Unit = {},
    challengeCard: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val runtime = remember { EngineRuntime.get(context) }
    val store = remember { SettingsStore(context) }
    val settings by store.settings.collectAsState(initial = Settings())
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val dayKey by runtime.todayKeys.collectAsStateWithLifecycle(runtime.todayKey())
    val attempts by remember(dayKey) { db.attempts().observeDay(dayKey) }.collectAsState(initial = emptyList())
    val usage by remember(dayKey) { db.usage().observeDay(dayKey) }.collectAsState(initial = emptyList())
    var accessibilityOn by remember { mutableStateOf(AccessibilityStatus.isEnabled(context)) }
    var stuck by remember { mutableStateOf(false) }
    var moreLeft by remember { mutableStateOf(0) }
    var resumes by remember { mutableStateOf(0) }
    LifecycleResumeEffect(Unit) {
        accessibilityOn = AccessibilityStatus.isEnabled(context)
        moreLeft = missingRecommended(context)
        resumes++
        onPauseOrDispose { }
    }
    LaunchedEffect(resumes) {
        kotlinx.coroutines.delay(2_000)
        stuck = AccessibilityStatus.isStuck(context)
    }
    var showPause by remember { mutableStateOf(false) }
    var strictPause by remember { mutableStateOf<Int?>(null) }

    fun pauseFor(option: Int) {
        Track.log(Event.SNOOZE, "option" to PauseOptions.keys[option], "strict" to settings.strictMode)
        runtime.launch { pauseNow(option, settings).let { store.setPause(it); PauseNotifier.show(context, it) } }
    }

    strictPause?.let { option ->
        val labels = listOf(R.string.pause_15m, R.string.pause_1h, R.string.pause_today)
        TypeToConfirm(
            title = stringResource(R.string.strict_pause_title, stringResource(labels[option])),
            body = stringResource(if (option == PauseOptions.TODAY) R.string.strict_pause_body_today else R.string.strict_pause_body, stringResource(labels[option])),
            target = stringResource(PauseOptions.strictSentence(option)),
            confirmLabel = stringResource(R.string.pause_confirm, stringResource(labels[option])),
            onBack = { strictPause = null },
            onConfirm = {
                pauseFor(option)
                strictPause = null
            },
        )
        return
    }

    val now = runtime.now()
    val pause = settings.pause?.takeIf { it.isActive(now.wallMs, now.elapsedMs) }
    val totals = HomeModel.totals(attempts)
    val rows = HomeModel.rows(apps, attempts, usage)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(sky).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(stringResource(R.string.brand))
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    if (pause != null) {
                        Track.log(Event.SNOOZE_END)
                        runtime.launch { store.setPause(null); PauseNotifier.cancel(context) }
                    } else showPause = true
                }) { Text(stringResource(if (pause != null) R.string.resume else R.string.pause), color = MumchitColors.Fg) }
                IconButton(onClick = onSettings) { UiIcon(MIcon.Settings, MumchitColors.Fg, contentDescription = stringResource(R.string.settings)) }
            }
            if (accessibilityOn && stuck) {
                Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MumchitColors.White).padding(16.dp)) {
                    Text(stringResource(R.string.stuck_title), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Gap(4)
                    Text(stringResource(R.string.stuck_body), fontSize = 13.sp, color = MumchitColors.FgSecondary)
                    Gap(12)
                    UiButton(stringResource(R.string.stuck_action), { AccessibilitySettings.open(context) })
                }
                Gap(12)
            }
            // 필수 권한은 켜져 있고 권장 권한이 남았으면, 한 번에 켜는 화면으로 가는 카드를 보여요.
            if (accessibilityOn && !stuck && moreLeft > 0) {
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MumchitColors.White)
                        .clickable(onClick = onPermissionsMore).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.more_card_title), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Gap(2)
                        Text(stringResource(R.string.more_card_body, moreLeft), fontSize = 13.sp, color = MumchitColors.FgSecondary)
                    }
                    Text(stringResource(R.string.more_card_action), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
                }
                Gap(12)
            }
            if (!accessibilityOn) {
                Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MumchitColors.White).padding(16.dp)) {
                    Text(stringResource(R.string.perm_off_title), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.perm_off_body), fontSize = 13.sp, color = MumchitColors.FgSecondary)
                    Gap(10)
                    UiButton(stringResource(R.string.perm_off_action), onOpenAccessibility)
                }
                Gap(12)
            }
            Text(AppLanguage.format(context, "MMMMEEEEd", Date()), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(4)
            Text(
                when {
                    pause != null -> stringResource(R.string.paused_title)
                    totals.attempts == 0 -> stringResource(R.string.first_title)
                    else -> stringResource(R.string.today_title, totals.attempts)
                },
                fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Gap(10)
            Mascot(if (!accessibilityOn || stuck) Mood.WORRIED else if (pause != null) Mood.CALM else Mood.CHEER, 140)
            Gap(6)
            UiBubble(
                when {
                    !accessibilityOn || stuck -> stringResource(R.string.bubble_perm_off)
                    pause != null -> stringResource(R.string.bubble_paused, AppLanguage.time(context, pause.untilWall))
                    else -> when (HomeModel.bubble(totals)) {
                        HomeModel.Bubble.FIRST -> stringResource(R.string.bubble_first)
                        HomeModel.Bubble.GREAT -> stringResource(R.string.bubble_great, totals.gaveUp)
                        HomeModel.Bubble.GOOD -> stringResource(R.string.bubble_good)
                        HomeModel.Bubble.WATCHING -> stringResource(R.string.bubble_watching)
                    }
                },
            )
            Gap(16)
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MumchitColors.White).padding(vertical = 14.dp)) {
                Stat(stringResource(R.string.stat_attempts), stringResource(R.string.times, totals.attempts), Modifier.weight(1f))
                Stat(stringResource(R.string.stat_gave_up), stringResource(R.string.times, totals.gaveUp), Modifier.weight(1f), highlight = true)
                Stat(stringResource(R.string.stat_opened), stringResource(R.string.times, totals.opened), Modifier.weight(1f))
            }
            // MainSolo, MainGroup: 진행 중인 도전이 있으면 카드로 보여줘요. 없으면 아무것도 그리지 않아요.
            challengeCard?.invoke()
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.apps_title), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onAddApp) { Text(stringResource(R.string.add_app), color = MumchitColors.SkyText) }
        }
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().clickable { onApp(r.app.pkg) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                UiAppIcon(r.app.pkg, r.app.label)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.app.label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            r.time != null && r.time.left > 0 -> stringResource(R.string.time_left, context.durationText(r.time.left))
                            r.time != null -> stringResource(R.string.time_spent)
                            r.freeLeft != null -> stringResource(R.string.free_left, r.freeLeft)
                            else -> stringResource(R.string.every_gave_up, r.gaveUp)
                        },
                        fontSize = 13.sp, color = MumchitColors.FgTertiary,
                    )
                }
                Text(
                    when {
                        r.time != null -> stringResource(R.string.time_used_of, r.time.used, r.app.timeMin)
                        r.freeLeft != null -> "${r.opened}/${r.app.freeN}"
                        else -> stringResource(R.string.times, r.opened)
                    },
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.Fg,
                )
            }
        }
        if (totals.attempts == 0 && pause == null) {
            Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MumchitColors.Gray50).padding(16.dp)) {
                Text(stringResource(R.string.first_tips_title), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Gap(6)
                listOf(R.string.first_tip1, R.string.first_tip2, R.string.first_tip3).forEach {
                    Text("• " + stringResource(it), fontSize = 13.sp, lineHeight = 19.sp, color = MumchitColors.FgSecondary)
                }
            }
        }
        Gap(24)
    }

    if (showPause) {
        PauseSheet(settings, onDismiss = { showPause = false }) { option ->
            showPause = false
            if (settings.strictMode) strictPause = option else pauseFor(option)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, highlight: Boolean = false) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 13.sp, color = MumchitColors.FgTertiary)
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = if (highlight) MumchitColors.SkyText else MumchitColors.Fg)
    }
}
