package app.mumchit.feature.settings

import app.mumchit.core.design.MumchitSheet
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mumchit.core.data.AppLocale
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiLanguageSheet
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiOptionSheet
import androidx.compose.ui.unit.sp
import app.mumchit.core.design.UiSectionLabel
import app.mumchit.core.design.UiSwitchRow
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.data.Event
import androidx.compose.material3.Text
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Track
import app.mumchit.engine.AccessibilityStatus
import app.mumchit.engine.EngineRuntime
import io.github.jan.supabase.auth.status.SessionStatus
import app.mumchit.engine.TypeToConfirm
import kotlinx.coroutines.launch

/** 설정 선택지. 기능 명세 1장. */
object SettingsOptions {
    /** 하루 시작 시간(분): 자정부터 오전 3시까지 한 시간 간격. 그 밖은 직접 정하기에서 30분 단위로 */
    val dayStart = listOf(0, 60, 120, 180)
    const val DAY_START_STEP = 30
    const val DAY_START_MAX = 6 * 60
    /** 급한 일 하루 횟수: 쓰지 않기, 1, 2, 3 */
    val emergency = listOf(0, 1, 2, 3)
}

private enum class Sheet { DAY_START, EMERGENCY, LANGUAGE }

/** Settings. 계정, 친구, 멈칫 플러스, 백업 줄은 그 단계에서 더해요. */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    versionName: String,
    onAccount: () -> Unit,
    onLogin: () -> Unit,
    onBackup: () -> Unit,
    onPlus: () -> Unit = {},
    onAccessibility: () -> Unit = {},
    onVisibility: () -> Unit = {},
    onTerms: () -> Unit = {},
    onSupport: () -> Unit = {},
    onVersion: () -> Unit = {},
    onBattery: () -> Unit = {},
) {
    val context = LocalContext.current
    val store = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    val settings by store.settings.collectAsState(initial = Settings())
    val account = remember { AccountRepository.get(context) }
    val session by account.sessionStatus.collectAsState()
    val loggedIn = session is SessionStatus.Authenticated
    val nickname by account.nickname.collectAsState(initial = null)
    // 확인 화면에서 돌아와도 보던 자리 그대로예요.
    val scroll = rememberScrollState()
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var confirmStrictOff by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var accessibilityOn by remember { mutableStateOf(AccessibilityStatus.isEnabled(context)) }
    var batteryOk by remember { mutableStateOf(ignoresBattery(context)) }
    val update = rememberUpdateState()
    LifecycleResumeEffect(Unit) {
        accessibilityOn = AccessibilityStatus.isEnabled(context)
        batteryOk = ignoresBattery(context)
        onPauseOrDispose { }
    }

    if (confirmStrictOff) {
        TypeToConfirm(
            title = stringResource(R.string.strict_off_title),
            body = stringResource(R.string.strict_off_body),
            target = stringResource(R.string.strict_off_sentence),
            confirmLabel = stringResource(R.string.strict_off_confirm),
            onBack = { confirmStrictOff = false },
            onConfirm = { scope.launch { store.setStrictMode(false) }; Track.log(Event.SETTING_CHANGE, "key" to "strict", "value" to false); confirmStrictOff = false },
        )
        return
    }

    // ResetDialog: 실수로 지우지 않게 닉네임을 똑같이 써야 지워져요. 로그인하지 않아 닉네임이 없으면 확인 문구를 써요.
    if (confirmReset) {
        val name = nickname?.takeIf { loggedIn && it.isNotBlank() }
        BackHandler { confirmReset = false }
        TypeToConfirm(
            title = stringResource(R.string.reset_q),
            body = stringResource(R.string.reset_body) + "\n\n" + stringResource(if (name != null) R.string.reset_type_name else R.string.reset_type_phrase),
            target = name ?: stringResource(R.string.reset_phrase),
            confirmLabel = stringResource(R.string.reset_confirm),
            onBack = { confirmReset = false },
            onConfirm = {
                confirmReset = false
                scope.launch {
                    MumchitDatabase.get(context).attempts().deleteAll()
                    MumchitDatabase.get(context).snoozes().deleteAll()
                    MumchitDatabase.get(context).usage().deleteAll()
                    Track.log(Event.RECORDS_RESET)
                    EngineRuntime.get(context).invalidateCounts()
                }
            },
            critical = true,
            inputLabel = stringResource(if (name != null) R.string.reset_input_name else R.string.reset_input_phrase),
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.settings_title))
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            if (!batteryOk) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    UiCallout(stringResource(R.string.battery_title), stringResource(R.string.battery_body))
                    Gap(8)
                    UiButton(stringResource(R.string.battery_fix), onBattery, variant = ButtonVariant.WEAK)
                }
            }
            if (update == UpdateState.AVAILABLE) {
                if (!batteryOk) Gap(8)
                UpdateBanner { context.openPlayStore() }
            }
            Gap(8)
            UiSectionLabel(stringResource(R.string.section_limit))
            UiSwitchRow(stringResource(R.string.strict), stringResource(R.string.strict_detail), settings.strictMode) { on ->
                // 엄격 모드를 켜는 건 바로, 끄는 건 문장을 따라 써야 해요.
                if (on) {
                    scope.launch { store.setStrictMode(true) }
                    Track.log(Event.SETTING_CHANGE, "key" to "strict", "value" to true)
                } else confirmStrictOff = true
            }
            UiListRow(stringResource(R.string.day_start), stringResource(R.string.day_start_detail), dayStartText(settings.dayStartMin), { sheet = Sheet.DAY_START })
            UiListRow(stringResource(R.string.emergency), stringResource(R.string.emergency_detail, settings.emergencyPerDay),
                emergencyText(settings.emergencyPerDay), { sheet = Sheet.EMERGENCY })
            app.mumchit.core.design.UiSectionDivider()
            UiSectionLabel(stringResource(R.string.section_account))
            // 만 14세 미만에게는 광고성 알림과 유료 안내를 보여주지 않아요.
            val under14 by account.under14.collectAsState(initial = false)
            if (loggedIn) {
                UiListRow(stringResource(R.string.account_row), onClick = onAccount)
                val vis by account.visibility.collectAsState(initial = "challenge_only")
                UiListRow(stringResource(R.string.visibility_title), value = stringResource(when (vis) {
                    "all_apps" -> R.string.visibility_all_short
                    "hidden" -> R.string.visibility_hidden_short
                    else -> R.string.visibility_challenge_short
                }), onClick = onVisibility)
                // 혜택 소식(광고성 알림) 받기. 끄면 바로 서버에 철회를 남겨요. 도전과 응원 알림과는 상관없어요.
                val marketing by account.marketing.collectAsState(initial = false)
                var marketingError by remember { mutableStateOf(false) }
                if (!under14) UiSwitchRow(stringResource(R.string.marketing_title), stringResource(if (marketingError) R.string.marketing_failed else R.string.marketing_detail), marketing) { on ->
                    scope.launch {
                        marketingError = runCatching { account.setMarketing(on) }.isFailure
                        if (!marketingError) Track.log(Event.SETTING_CHANGE, "key" to "marketing", "value" to on)
                    }
                }
            } else {
                UiListRow(stringResource(R.string.login_row), stringResource(R.string.login_row_detail), stringResource(R.string.login_none), onLogin)
            }
            app.mumchit.core.design.UiSectionDivider()
            UiSectionLabel(stringResource(R.string.section_etc))
            UiListRow(
                stringResource(R.string.permission),
                value = stringResource(when {
                    !accessibilityOn -> R.string.permission_off
                    AccessibilityStatus.isStuck(context) -> R.string.permission_stuck
                    else -> R.string.permission_ok
                }),
                onClick = onAccessibility,
            )
            if (!under14) UiListRow(stringResource(R.string.plus_row), onClick = onPlus)
            if (loggedIn) UiListRow(stringResource(R.string.backup), onClick = onBackup)
            UiListRow(stringResource(R.string.battery_guide_row), onClick = onBattery)
            UiListRow(stringResource(R.string.reset), onClick = { confirmReset = true })
            UiListRow(stringResource(app.mumchit.core.design.R.string.language_row), value = AppLocale.nameOf(context), onClick = { sheet = Sheet.LANGUAGE })
            app.mumchit.core.design.UiSectionDivider()
            UiSectionLabel(stringResource(R.string.section_info))
            UiListRow(stringResource(R.string.terms_title), onClick = onTerms)
            UiListRow(stringResource(R.string.support_title), stringResource(R.string.support_row_detail), onClick = onSupport)
            val sharing by Track.sharing.collectAsState()
            if (!sharing.blocked && !under14) {
                UiSwitchRow(stringResource(R.string.usage_share), stringResource(R.string.usage_share_detail), sharing.basic) { Track.setBasic(it) }
                if (sharing.basic) UiSwitchRow(stringResource(R.string.usage_share_pause), stringResource(R.string.usage_share_pause_detail), sharing.pause) {
                    Track.setPause(it, "settings")
                }
            }
            UiListRow(
                stringResource(R.string.version),
                detail = if (update == UpdateState.AVAILABLE) stringResource(R.string.update_available) else null,
                value = versionName, onClick = onVersion, highlightDetail = true,
            )
            // 테스트 기간 진단: 판정 기록과 오류 기록을 복사해서 전해 줄 수 있어요.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val copied = stringResource(R.string.error_log_copied)
            UiListRow(stringResource(R.string.error_log), stringResource(R.string.error_log_detail), onClick = {
                val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("mumchit", app.mumchit.core.data.DiagLog.report(ctx)))
                android.widget.Toast.makeText(ctx, copied, android.widget.Toast.LENGTH_SHORT).show()
            })
            Gap(24)
        }
    }

    when (sheet) {
        Sheet.DAY_START -> DayStartSheet(settings.dayStartMin, onDismiss = { sheet = null }) { m ->
            scope.launch {
                store.setDayStart(m)
                Track.log(Event.SETTING_CHANGE, "key" to "day_start", "value" to m)
                // 도전 시작 시각은 서버가 정해서 하루 시작 시간을 서버에도 알려요. 실패하면 다음에 앱을 열 때 다시 알려요.
                if (loggedIn) runCatching { account.syncSettings() }
            }
            sheet = null
        }
        Sheet.EMERGENCY -> UiOptionSheet(
            stringResource(R.string.emergency), stringResource(R.string.emergency_desc),
            SettingsOptions.emergency.map { emergencyText(it) }, selected = SettingsOptions.emergency.indexOf(settings.emergencyPerDay),
            saveLabel = stringResource(R.string.save), onDismiss = { sheet = null },
        ) { i ->
            scope.launch { store.setEmergencyPerDay(SettingsOptions.emergency[i]) }
            Track.log(Event.SETTING_CHANGE, "key" to "emergency", "value" to SettingsOptions.emergency[i])
            sheet = null
        }
        Sheet.LANGUAGE -> UiLanguageSheet(AppLocale.chosen(context), AppLocale.names, onDismiss = { sheet = null }) {
            sheet = null
            Track.log(Event.SETTING_CHANGE, "key" to "language", "value" to (it ?: "system"))
            AppLocale.choose(context, it)
        }
        null -> Unit
    }
}

@Composable
private fun dayStartText(min: Int): String = when {
    min == 0 -> stringResource(R.string.midnight)
    min % 60 == 0 -> stringResource(R.string.am_hour, min / 60)
    min < 60 -> stringResource(R.string.midnight_half)
    else -> stringResource(R.string.am_hour_half, min / 60)
}

/** OptDayStart: 자정부터 오전 3시까지 고르거나, 직접 정하기에서 30분 단위로 맞춰요. */
@Composable
private fun DayStartSheet(current: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val presets = SettingsOptions.dayStart
    var custom by remember { mutableStateOf(current !in presets) }
    var pick by remember { mutableStateOf(current) }
    var customMin by remember { mutableStateOf(if (current in presets) 240 else current) }
    MumchitSheet(onDismiss, footer = {
        UiButton(stringResource(R.string.save), { onSave(if (custom) customMin else pick) })
    }) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.day_start), fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text(stringResource(R.string.day_start_desc), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(4)
            presets.forEach { m ->
                app.mumchit.core.design.UiSelectCard(dayStartText(m), { custom = false; pick = m }, on = !custom && pick == m)
            }
            app.mumchit.core.design.UiSelectCard(
                stringResource(R.string.day_start_custom), { custom = true },
                detail = if (custom) null else stringResource(R.string.day_start_custom_detail),
                meta = if (custom) null else dayStartText(customMin),
                on = custom,
            )
            if (custom) {
                app.mumchit.core.design.UiStepper(
                    value = dayStartText(customMin),
                    onMinus = { customMin -= SettingsOptions.DAY_START_STEP },
                    onPlus = { customMin += SettingsOptions.DAY_START_STEP },
                    minusEnabled = customMin > 0,
                    plusEnabled = customMin < SettingsOptions.DAY_START_MAX,
                    minusLabel = stringResource(R.string.step_earlier),
                    plusLabel = stringResource(R.string.step_later),
                )
            }
        }
    }
}

@Composable
private fun emergencyText(n: Int): String =
    if (n == 0) stringResource(R.string.emergency_none) else stringResource(R.string.emergency_n, n)

private fun ignoresBattery(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: true

private fun openBattery(context: Context) {
    // 바로 묻는 화면은 정책상 제한이 있어서 목록 화면을 열어요.
    runCatching {
        context.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
