package app.mumchit.feature.onboarding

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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mumchit.core.data.InstalledApps
import app.mumchit.core.data.Track
import app.mumchit.core.design.BottomArea
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitSheet
import app.mumchit.core.design.MumchitType
import app.mumchit.core.design.PermissionState
import app.mumchit.core.design.UiAppIcon
import app.mumchit.core.design.UiBubble
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCheckbox
import app.mumchit.core.design.UiIcon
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
 * 무엇을 왜 확인하는지 알리고 동의를 받은 뒤, 아래 시트에서 켜는 방법을 보여 주고 설정으로 가요.
 * 켜는 순간 서비스가 멈칫을 다시 앞으로 불러와요(PermissionWatch).
 */
@Composable
fun AccessSetupScreen(onBack: () -> Unit, step: String?, onGranted: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(PermissionStatus.read(context)) }
    var guide by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf(false) }
    // 설정에 다녀왔는데 아직 꺼져 있을 때예요. 시트를 그대로 두고 제목만 바꿔서 이어서 켤 수 있게 해요.
    var missed by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        status = PermissionStatus.read(context)
        missed = opened && !status.accessibility
        onPauseOrDispose { }
    }
    LaunchedEffect(status.accessibility) { if (status.accessibility) onGranted() }
    // 멈칫 화면 기록을 보낼지 아직 동의하지 않았으면 여기서 함께 물어봐요. 고르는 동안 안내가 사라지지 않게 처음 값을 써요.
    val askShare = remember { Track.sharing.value.let { it.basic && !it.pause && !it.blocked } }
    var share by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(skyGradient)) {
        UiTopNav(onBack = onBack, step = step)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                UiBubble(stringResource(R.string.access_bubble))
                Gap(8)
                Mascot(Mood.CHEER, 148)
            }
            Gap(8)
            // 무엇을 왜 확인하는지는 스크롤하지 않아도 보이게 제목 바로 아래에 둬요(Play 접근성 정책).
            UiPageHeading(stringResource(R.string.access_title), stringResource(R.string.disclosure_body))
            Gap(12)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AccessFact(MIcon.EyeOff, stringResource(R.string.disclosure_screen_title), stringResource(R.string.disclosure_screen_body))
                AccessFact(MIcon.Phone, stringResource(R.string.disclosure_saved))
                AccessFact(MIcon.Users, stringResource(R.string.disclosure_friends))
            }
            Gap(16)
        }
        BottomArea {
            // 고르지 않아도 접근성은 똑같이 켤 수 있어요. 처음에는 꺼 둬요.
            if (askShare) ShareCheck(share) { share = it }
            // 공개 안내에 동의하는 버튼이에요(Play 접근성 정책).
            UiButton(stringResource(R.string.access_agree), {
                if (askShare) Track.setPause(share, "disclosure")
                guide = true
            })
        }
    }

    if (guide) AccessGuideSheet(missed, onDismiss = { guide = false }) {
        opened = true
        AccessibilitySettings.open(context)
    }
}

/** 아이콘과 한 가지 사실. 덧붙일 말이 없으면 제목만 보여요. */
@Composable
private fun AccessFact(icon: MIcon, title: String, detail: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).background(MumchitColors.SkyCard, CircleShape), contentAlignment = Alignment.Center) {
            UiIcon(icon, MumchitColors.SkyText, size = 22.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold, color = MumchitColors.Fg)
            if (detail != null) Text(detail, fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
        }
    }
}

@Composable
private fun ShareCheck(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 12.dp),
    ) {
        UiCheckbox(on)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stringResource(R.string.disclosure_share_title)) }
                append(" ")
                withStyle(SpanStyle(fontSize = MumchitType.Caption2, color = MumchitColors.FgTertiary)) { append(stringResource(R.string.disclosure_share_tag)) }
            }, fontSize = MumchitType.Body2, color = MumchitColors.Fg)
            Text(stringResource(R.string.disclosure_share_body), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
        }
    }
}

/** 설정에서 무엇을 누르면 되는지 단계마다 말과 그림으로 보여 줘요. 그림은 실제 설정 화면을 단순하게 따라 그렸어요. */
@Composable
private fun AccessGuideSheet(missed: Boolean, onDismiss: () -> Unit, onOpen: () -> Unit) {
    val samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    val app = stringResource(R.string.guide_app)
    val pkg = LocalContext.current.packageName
    MumchitSheet(onDismiss, footer = {
        UiButton(stringResource(if (missed) R.string.access_cta_again else R.string.access_open), onOpen)
    }) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(if (missed) R.string.access_missed_title else R.string.guide_heading), Modifier.semantics { heading() },
                fontSize = MumchitType.Title2, fontWeight = FontWeight.Bold)
            Gap(4)
            Text(stringResource(when {
                !missed -> R.string.guide_sub
                samsung -> R.string.access_missed_samsung
                else -> R.string.access_missed_other
            }), fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary)
            Gap(16)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                var n = 1
                if (samsung) GuideStep(n++, stringResource(R.string.guide_step_installed)) {
                    Text(stringResource(R.string.guide_installed), Modifier.weight(1f), fontSize = MumchitType.Body2)
                    UiIcon(MIcon.ChevronRight, MumchitColors.FgTertiary, size = 18.dp)
                }
                GuideStep(n++, stringResource(R.string.guide_step_app)) {
                    UiAppIcon(pkg, app, sizeDp = 32)
                    Text(app, Modifier.weight(1f).padding(start = 12.dp), fontSize = MumchitType.Body2)
                    UiIcon(MIcon.ChevronRight, MumchitColors.FgTertiary, size = 18.dp)
                }
                // 삼성은 스위치 이름이 꺼져 있을 때 "사용 안 함"이에요. 바로 아래 "멈칫 바로가기" 스위치와 헷갈리지 않게 그 이름으로 말해요.
                GuideStep(n++, stringResource(if (samsung) R.string.guide_step_toggle_samsung else R.string.guide_step_toggle), strong = true) {
                    UiAppIcon(pkg, app, sizeDp = 32)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(app, fontSize = MumchitType.Body2)
                        // "사용 중"은 삼성 설정에 나오는 말이에요.
                        if (samsung) Text(stringResource(R.string.guide_toggle), fontSize = MumchitType.Caption2, color = MumchitColors.SkyText)
                    }
                    FakeSwitch()
                }
                GuideStep(n, stringResource(R.string.guide_step_allow)) {
                    // 안드로이드 확인 창에 나오는 버튼 순서 그대로예요.
                    listOf(R.string.guide_uninstall_btn, R.string.guide_deny_btn).forEach {
                        Text(stringResource(it), Modifier.weight(1f), fontSize = MumchitType.Caption1,
                            color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
                        Box(Modifier.width(1.dp).height(18.dp).background(MumchitColors.Disabled))
                    }
                    Text(stringResource(R.string.guide_allow_btn), Modifier.weight(1f), fontSize = MumchitType.Caption1,
                        fontWeight = FontWeight.Bold, color = MumchitColors.SkyText, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** 번호와 할 일 한 줄, 그 아래에 설정에서 보게 될 모양. 그림은 할 일과 같은 내용이라 화면 읽기에서는 건너뛰어요. */
@Composable
private fun GuideStep(number: Int, label: String, strong: Boolean = false, picture: @Composable RowScope.() -> Unit) {
    Row {
        Box(Modifier.size(24.dp).background(MumchitColors.SkyCard, CircleShape), contentAlignment = Alignment.Center) {
            Text("$number", fontSize = MumchitType.Caption1, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold)
            Gap(8)
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .border(if (strong) 1.5.dp else 1.dp, if (strong) MumchitColors.Control else MumchitColors.Line, shape)
                    .padding(horizontal = 14.dp, vertical = 8.dp).clearAndSetSemantics { },
                verticalAlignment = Alignment.CenterVertically, content = picture,
            )
        }
    }
}

@Composable
private fun FakeSwitch() {
    Box(Modifier.width(40.dp).height(24.dp).background(MumchitColors.Control, RoundedCornerShape(12.dp)).padding(3.dp),
        contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(18.dp).background(MumchitColors.White, CircleShape))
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
