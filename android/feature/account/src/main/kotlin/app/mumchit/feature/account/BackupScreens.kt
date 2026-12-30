package app.mumchit.feature.account

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.ApiException
import app.mumchit.core.account.BackupInfo
import app.mumchit.core.account.ExportRequest
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiSwitchRow
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** Backup: 기록 백업 */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    val last by repo.lastBackup.collectAsState(initial = null)
    val auto by repo.autoBackup.collectAsState(initial = true)
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val done = stringResource(R.string.backup_done)
    val restored = stringResource(R.string.restore_done)
    val failed = stringResource(R.string.backup_failed)
    val restoreFailed = stringResource(R.string.restore_failed)
    val none = stringResource(R.string.no_backup)

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.backup_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.backup_head), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                Gap(6)
                Text(stringResource(R.string.backup_sub), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            }
            Gap(16)
            UiListRow(stringResource(R.string.backup_last), value = last?.let {
                DateUtils.getRelativeTimeSpanString(it.first, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
            } ?: stringResource(R.string.backup_never))
            last?.let { UiListRow(stringResource(R.string.backup_size), value = Formatter.formatShortFileSize(context, it.second)) }
            UiSwitchRow(stringResource(R.string.backup_auto), stringResource(R.string.backup_auto_detail), auto) { on -> scope.launch { repo.setAutoBackup(on) } }
            Gap(16)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UiButton(stringResource(R.string.backup_now), {
                    busy = true; message = null
                    scope.launch {
                        message = runCatching { Backups.upload(context) }.fold({ done }, { failed })
                        busy = false
                    }
                }, enabled = !busy)
                UiButton(stringResource(R.string.restore), { confirmRestore = true }, enabled = !busy, variant = ButtonVariant.WEAK)
                Text(stringResource(R.string.restore_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                message?.let { Text(it, fontSize = 13.sp, color = MumchitColors.FgSecondary) }
            }
        }
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(R.string.restore_q)) },
            text = { Text(stringResource(R.string.restore_q_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false; busy = true; message = null
                    scope.launch {
                        message = try {
                            Backups.restore(context); restored
                        } catch (e: ApiException) {
                            if (e.code == "NO_BACKUP") none else restoreFailed
                        } catch (_: Exception) {
                            restoreFailed
                        }
                        busy = false
                    }
                }) { Text(stringResource(R.string.restore_confirm), color = MumchitColors.CriticalText) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.cancel)) } },
            containerColor = MumchitColors.White,
        )
    }
}

/** BackupOffer: 다시 설치한 뒤 로그인했을 때 백업 불러오기 제안 */
@Composable
fun BackupOfferScreen(info: BackupInfo, onDone: () -> Unit) {
    TrackScreen("BackupOffer")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.restore_failed)
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(48)
        Mascot(Mood.CHEER, 140)
        Gap(16)
        Text(stringResource(R.string.offer_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Gap(6)
        Text(stringResource(R.string.offer_sub), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
        Gap(20)
        UiListRow(stringResource(R.string.backup_last), value = info.createdAt.take(10))
        if (info.days != null || info.apps != null) {
            UiListRow(stringResource(R.string.offer_records), value = stringResource(R.string.offer_records_value, info.days ?: 0, info.apps ?: 0))
        }
        Box(Modifier.weight(1f))
        error?.let { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
        UiButton(stringResource(R.string.offer_restore), {
            busy = true
            scope.launch {
                runCatching { Backups.restore(context) }.onSuccess { onDone() }.onFailure { error = failed }
                busy = false
            }
        }, enabled = !busy)
        UiTextLink(stringResource(R.string.offer_fresh), onDone)
        Text(stringResource(R.string.offer_note), fontSize = 13.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
        Gap(8)
    }
}

/** DataExport: 내 정보 내려받기. 요청하고, 준비되면 이 휴대폰 기록까지 담아 파일로 저장해요. */
@Composable
fun DataExportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var latest by remember { mutableStateOf<ExportRequest?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val ok = stringResource(R.string.export_ok)
    val cooldown = stringResource(R.string.export_cooldown)
    val failed = stringResource(R.string.export_request_failed)
    val saved = stringResource(R.string.export_saved)
    val saveFailed = stringResource(R.string.export_save_failed)
    val fileName = stringResource(R.string.export_file_name)

    // 알림을 보고 돌아왔을 때도 준비됐는지 다시 봐요.
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    LaunchedEffect(refresh) { runCatching { repo.latestExport() }.onSuccess { latest = it } }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            message = try {
                Exports.save(context, uri)
                saved
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                saveFailed
            } finally {
                busy = false
            }
        }
    }
    val ready = latest?.isReady(Clock.System.now()) == true
    val preparing = latest?.isPreparing == true

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.export_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.export_head), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
                Gap(6)
                Text(stringResource(when {
                    ready -> R.string.export_ready_sub
                    preparing -> R.string.export_preparing_sub
                    else -> R.string.export_sub
                }), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                Gap(16)
                listOf(R.string.export_item1, R.string.export_item2, R.string.export_item3).forEach {
                    Text("• " + stringResource(it), fontSize = 14.sp, modifier = Modifier.padding(vertical = 4.dp))
                }
                Gap(12)
                Text(stringResource(R.string.export_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
                message?.let { Gap(12); Text(it, fontSize = 14.sp, color = MumchitColors.FgSecondary) }
            }
        }
        Box(Modifier.padding(16.dp)) {
            if (ready) {
                UiButton(stringResource(R.string.export_save), { save.launch(fileName) }, enabled = !busy)
            } else {
                UiButton(stringResource(R.string.export_request), {
                    busy = true
                    scope.launch {
                        message = try {
                            repo.requestExport()
                            refresh++
                            ok
                        } catch (e: ApiException) {
                            if (e.code == "EXPORT_COOLDOWN") cooldown else failed
                        } catch (_: Exception) {
                            failed
                        }
                        busy = false
                    }
                }, enabled = !busy && !preparing)
            }
        }
    }
}

/** OtherDeviceLogin: 다른 휴대폰에서 로그인했어요 */
@Composable
fun OtherDeviceLoginScreen(onRelogin: () -> Unit, onOk: () -> Unit) {
    TrackScreen("OtherDeviceLogin")
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(Mood.WORRIED, 140)
        Gap(16)
        Text(stringResource(R.string.other_title), fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Gap(8)
        Text(stringResource(R.string.other_body1), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Text(stringResource(R.string.other_body2), fontSize = 14.sp, color = MumchitColors.FgSecondary)
        Gap(24)
        UiButton(stringResource(R.string.other_relogin), onRelogin, variant = ButtonVariant.WEAK)
        Gap(8)
        UiButton(stringResource(R.string.other_ok), onOk)
    }
}
