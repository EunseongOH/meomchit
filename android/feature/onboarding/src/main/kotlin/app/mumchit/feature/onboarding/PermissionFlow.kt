package app.mumchit.feature.onboarding

import app.mumchit.core.design.MIcon
import app.mumchit.core.design.UiIcon
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mumchit.core.data.InstalledApps
import app.mumchit.core.data.Track
import app.mumchit.core.design.BottomArea
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import app.mumchit.core.design.PermissionState
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiPageHeading
import app.mumchit.core.design.UiPermissionRow
import app.mumchit.core.design.UiTopNav
import app.mumchit.engine.AccessibilitySettings
import app.mumchit.engine.PermissionWatch
import kotlinx.coroutines.delay

/** 권장 권한. 앱 안에서 바로 끝나는 알림을 먼저, 설정 화면을 다녀와야 하는 것은 뒤에 둬요. */
enum class Recommended { NOTIFICATIONS, USAGE, BATTERY }

fun PermissionStatus.missingRecommended(): List<Recommended> = buildList {
    if (!notifications) add(Recommended.NOTIFICATIONS)
    if (!usage) add(Recommended.USAGE)
    if (!battery) add(Recommended.BATTERY)
}

private fun Context.batteryFree() = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

private fun Context.openFirst(vararg intents: Intent): Boolean {
    for (i in intents) {
        try { startActivity(i); return true } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
    }
    return false
}

/**
 * PermissionAccess: 필수 권한(접근성) 한 가지만 받는 화면.
 * 공개 안내와 켜는 방법을 한 화면에 두고, 동의하면 멈칫 항목으로 바로 가요.
 * 켜는 순간 서비스가 멈칫을 다시 앞으로 불러와요(PermissionWatch).
 */
@Composable
fun AccessSetupScreen(onBack: () -> Unit, step: String?, onGranted: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(PermissionStatus.read(context)) }
    var tried by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        status = PermissionStatus.read(context)
        onPauseOrDispose { }
    }
    LaunchedEffect(status.accessibility) { if (status.accessibility) onGranted() }
    // 멈칫 화면 기록을 보낼지 아직 동의하지 않았으면 여기서 함께 물어봐요. 고르는 동안 안내가 사라지지 않게 처음 값을 써요.
    val askShare = remember { Track.sharing.value.let { it.basic && !it.pause } }
    val samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, step = step)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // 무엇을 왜 확인하는지는 스크롤하지 않아도 보이게 제목 바로 아래에 둬요(Play 접근성 정책).
            UiPageHeading(stringResource(R.string.access_title), stringResource(R.string.disclosure_body))
            Gap(16)
            AccessGuide(samsung)
            Gap(8)
            Text(stringResource(R.string.access_sub), Modifier.padding(horizontal = 16.dp),
                fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
            Gap(24)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tried && !status.accessibility) {
                    UiCallout(stringResource(R.string.access_missed_title), stringResource(
                        if (samsung) R.string.access_missed_samsung else R.string.access_missed_other), brand = true, icon = MIcon.Alert)
                }
                UiCallout(stringResource(R.string.disclosure_not_title), stringResource(R.string.disclosure_not_body), icon = MIcon.EyeOff)
                UiCallout(stringResource(R.string.disclosure_keep_title), stringResource(R.string.disclosure_keep_body), icon = MIcon.Phone)
                if (askShare) UiCallout(stringResource(R.string.disclosure_share_title), stringResource(R.string.disclosure_share_body), icon = MIcon.Info)
            }
            Gap(16)
        }
        BottomArea {
            // 공개 안내에 동의하는 버튼이에요(Play 접근성 정책). 누르면 설정의 멈칫 항목이 열려요.
            UiButton(stringResource(if (tried) R.string.access_cta_again else R.string.access_cta), {
                if (askShare && !tried) Track.setPause(true, "disclosure")
                tried = true
                AccessibilitySettings.open(context)
            })
            // 멈칫 화면 기록을 보내지 않아도 접근성은 똑같이 켤 수 있어요.
            if (askShare && !tried) UiButton(stringResource(R.string.access_cta_no_share), {
                tried = true
                AccessibilitySettings.open(context)
            }, variant = ButtonVariant.GHOST, large = false)
        }
    }
}

/** 설정에서 무엇을 누르면 되는지 그림으로 보여 줘요. 실제 설정 화면을 단순하게 따라 그렸어요. */
@Composable
private fun AccessGuide(samsung: Boolean) {
    val steps = buildList {
        if (samsung) add(GuideStep(stringResource(R.string.guide_installed), null))
        add(GuideStep(stringResource(R.string.guide_app), null))
        add(GuideStep(stringResource(R.string.guide_toggle), true))
        add(GuideStep(stringResource(R.string.guide_allow), false))
    }
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MumchitColors.Gray50).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.guide_heading), Modifier.semantics { heading() },
            fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold, color = MumchitColors.FgSecondary)
        steps.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).background(MumchitColors.Fg, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", fontSize = MumchitType.Caption1, fontWeight = FontWeight.Bold, color = MumchitColors.White)
                }
                Spacer(Modifier.width(12.dp))
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(MumchitColors.White)
                        .border(1.dp, MumchitColors.Line, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.label, Modifier.weight(1f), fontSize = MumchitType.Body2, fontWeight = FontWeight.Medium)
                    when (s.toggle) {
                        true -> FakeSwitch()
                        false -> Text(stringResource(R.string.guide_allow_btn), fontSize = MumchitType.Body2,
                            fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
                        null -> UiIcon(MIcon.ChevronRight, MumchitColors.FgSecondary, size = 20.dp)
                    }
                }
            }
        }
    }
}

private data class GuideStep(val label: String, val toggle: Boolean?)

@Composable
private fun FakeSwitch() {
    Box(Modifier.width(36.dp).height(20.dp).background(MumchitColors.Control, RoundedCornerShape(10.dp)).padding(2.dp),
        contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(16.dp).background(MumchitColors.White, CircleShape))
    }
}

/**
 * PermissionMore: 권장 권한을 한 번에 켜는 화면. 온보딩과 홈의 "준비 마저 하기"에서 같이 써요.
 * "한 번에 켜기"를 누르면 알림(앱 안 창) → 사용 기록 → 배터리 순서로 이어서 열고,
 * 하나가 켜져서 돌아오면 다음 것을 바로 열어요. 켜지 않고 돌아오면 멈춰서 이용자가 고르게 해요.
 */
@Composable
fun RecommendedPermissionsScreen(onBack: () -> Unit, step: String?, onDone: () -> Unit, laterLabel: Int = R.string.perm_skip, onBatteryGuide: (() -> Unit)? = null) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(PermissionStatus.read(context)) }
    var chaining by remember { mutableStateOf(false) }
    var waitingFor by remember { mutableStateOf<Recommended?>(null) }
    var resumes by remember { mutableStateOf(0) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = PermissionStatus.read(context)
        resumes++
    }
    fun launch(kind: Recommended) {
        waitingFor = kind
        when (kind) {
            Recommended.NOTIFICATIONS ->
                if (Build.VERSION.SDK_INT >= 33 && !status.notificationsDeniedBefore(context)) {
                    notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.openFirst(SettingsIntents.notifications(context))
                }
            Recommended.USAGE -> {
                PermissionWatch.expect(context) { InstalledApps.hasUsageAccess(context) }
                context.openFirst(SettingsIntents.usage(context), SettingsIntents.usageFallback())
            }
            Recommended.BATTERY -> {
                PermissionWatch.expect(context) { context.batteryFree() }
                context.openFirst(SettingsIntents.battery(context), SettingsIntents.batteryFallback())
            }
        }
    }
    LifecycleResumeEffect(Unit) {
        PermissionWatch.stop()
        status = PermissionStatus.read(context)
        resumes++
        onPauseOrDispose { }
    }
    // 돌아올 때마다: 방금 켜러 간 것이 켜졌으면 다음 것을 열고, 안 켜졌으면 이어 열기를 멈춰요.
    LaunchedEffect(resumes) {
        val w = waitingFor ?: return@LaunchedEffect
        val missing = status.missingRecommended()
        if (w in missing) { chaining = false; waitingFor = null; return@LaunchedEffect }
        waitingFor = null
        if (chaining) {
            val next = missing.firstOrNull()
            if (next == null) chaining = false else { delay(500); launch(next) }
        }
    }
    val missing = status.missingRecommended()
    val granted = stringResource(R.string.granted)

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, step = step)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiPageHeading(
                stringResource(if (missing.isEmpty()) R.string.more_title_done else R.string.more_title),
                stringResource(R.string.more_sub),
            )
            Gap(8)
            UiPermissionRow(stringResource(R.string.perm_notif), stringResource(R.string.perm_notif_detail),
                if (status.notifications) PermissionState.GRANTED else PermissionState.NEEDED, { chaining = false; launch(Recommended.NOTIFICATIONS) }, granted)
            UiPermissionRow(stringResource(R.string.perm_usage), stringResource(R.string.perm_usage_detail),
                if (status.usage) PermissionState.GRANTED else PermissionState.NEEDED, { chaining = false; launch(Recommended.USAGE) }, granted)
            UiPermissionRow(stringResource(R.string.perm_battery), stringResource(R.string.perm_battery_detail),
                if (status.battery) PermissionState.GRANTED else PermissionState.NEEDED, { chaining = false; launch(Recommended.BATTERY) }, granted)
            Gap(12)
            Text(stringResource(R.string.more_note), Modifier.padding(horizontal = 16.dp),
                fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
            if (onBatteryGuide != null) app.mumchit.core.design.UiTextLink(stringResource(R.string.battery_more), onBatteryGuide)
        }
        BottomArea {
            if (missing.isEmpty()) {
                UiButton(stringResource(R.string.next), onDone)
            } else {
                UiButton(stringResource(R.string.more_cta, missing.size), {
                    chaining = true
                    launch(missing.first())
                })
                UiButton(stringResource(laterLabel), onDone, variant = ButtonVariant.GHOST, large = false)
            }
        }
    }
}

/** 알림을 한 번 거절했으면 다시 묻는 창이 뜨지 않아서 설정 화면으로 보내요. */
private fun PermissionStatus.notificationsDeniedBefore(context: Context): Boolean {
    val activity = context as? android.app.Activity ?: return false
    val prefs = context.getSharedPreferences("perm", Context.MODE_PRIVATE)
    val asked = prefs.getBoolean("notif_asked", false)
    prefs.edit().putBoolean("notif_asked", true).apply()
    return asked && !activity.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)
}
