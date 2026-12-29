package app.mumchit.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.ApiException
import app.mumchit.core.design.BottomArea
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiOptionSheet
import app.mumchit.core.design.UiPageHeading
import app.mumchit.core.design.UiSectionDivider
import app.mumchit.core.design.UiSectionLabel
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiSwitchRow
import app.mumchit.core.design.UiStepNumber
import app.mumchit.core.design.UiTopNav
import kotlinx.coroutines.launch

/** 웹에 둔 약관과 정책. 앱에는 공개 값만 둬요. */
object LegalLinks {
    const val BASE = "https://meomchit.sortify.kr"
    const val TERMS = "$BASE/terms/"
    const val PRIVACY = "$BASE/privacy/"
    const val SUPPORT_EMAIL = "euneunhanlife@naver.com"
}

internal fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Visibility: 친구에게 보여줄 기록(기능 명세 7.3).
 * 도전 중에는 "보여주지 않기"를 고를 수 없어요. 서버가 다시 확인하고, 앱도 미리 막아요.
 */
@Composable
fun VisibilityScreen(onBack: () -> Unit, inChallenge: Boolean) {
    val context = LocalContext.current
    val repo = remember { AccountRepository.get(context) }
    val current by repo.visibility.collectAsState(initial = "challenge_only")
    val scope = rememberCoroutineScope()
    var pick by remember(current) { mutableStateOf(current) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val offline = stringResource(R.string.offline_retry)
    val locked = stringResource(R.string.visibility_hidden_locked)
    val options = listOf(
        Triple("challenge_only", R.string.visibility_challenge, R.string.visibility_challenge_detail),
        Triple("all_apps", R.string.visibility_all, R.string.visibility_all_detail),
        Triple("hidden", R.string.visibility_hidden, R.string.visibility_hidden_detail),
    )
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.visibility_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiPageHeading(stringResource(R.string.visibility_heading), stringResource(R.string.visibility_sub))
            Gap(8)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (key, title, detail) ->
                    val disabled = key == "hidden" && inChallenge
                    UiSelectCard(
                        stringResource(title), { if (!disabled) { pick = key; error = null } },
                        on = pick == key, detail = if (disabled) locked else stringResource(detail),
                        mode = SelectMode.RADIO, disabled = disabled,
                    )
                }
                Gap(8)
                UiCallout(null, stringResource(R.string.visibility_note), icon = MIcon.EyeOff)
                error?.let { Text(it, fontSize = MumchitType.Caption1, color = MumchitColors.CriticalText) }
            }
        }
        BottomArea {
            UiButton(stringResource(R.string.save), {
                busy = true
                scope.launch {
                    try {
                        repo.updateSettings(visibility = pick)
                        onBack()
                    } catch (e: ApiException) {
                        error = if (e.code == "CHALLENGE_ACTIVE") locked else offline
                    } catch (_: Exception) {
                        error = offline
                    } finally {
                        busy = false
                    }
                }
            }, enabled = pick != current, loading = busy)
        }
    }
}

/** TermsList: 약관과 정책. 본문은 앱 안에 넣어 둔 문서를 바로 열어요(인터넷이 없어도 돼요). */
@Composable
fun TermsListScreen(onBack: () -> Unit) {
    var viewing by remember { mutableStateOf<app.mumchit.core.design.LegalDoc?>(null) }
    viewing?.let { app.mumchit.core.design.LegalDocScreen(it) { viewing = null }; return }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.terms_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Gap(8)
            UiListRow(stringResource(R.string.terms_service), onClick = { viewing = app.mumchit.core.design.LegalDoc.Terms })
            UiListRow(stringResource(R.string.terms_privacy), onClick = { viewing = app.mumchit.core.design.LegalDoc.Privacy })
            if (AppLanguage.of(LocalContext.current) == AppLanguage.JAPANESE) {
                UiListRow(stringResource(app.mumchit.core.design.R.string.legal_commerce), onClick = { viewing = app.mumchit.core.design.LegalDoc.Commerce })
            }
            Gap(8)
            Text(stringResource(R.string.terms_note), Modifier.padding(horizontal = 16.dp), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
        }
    }
}

/** Support: 자주 묻는 질문과 메일로 문의하기. 기능 건의도 문의 항목 중 하나예요. 기록 내용은 보내지 않아요. */
@Composable
fun SupportScreen(onBack: () -> Unit, versionName: String) {
    val context = LocalContext.current
    val questions = stringArrayResource(R.array.faq_q)
    val answers = stringArrayResource(R.array.faq_a)
    var open by remember { mutableStateOf<Int?>(null) }
    var withDevice by remember { mutableStateOf(true) }
    var choosing by remember { mutableStateOf(false) }
    val ideaBody = stringResource(R.string.support_idea_body)
    val deviceLine = stringResource(R.string.support_device_line, versionName, Build.MANUFACTURER, Build.MODEL, Build.VERSION.SDK_INT)
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.support_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiSectionLabel(stringResource(R.string.faq))
            questions.forEachIndexed { i, q ->
                Column(Modifier.fillMaxWidth().clickable { open = if (open == i) null else i }.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q, Modifier.weight(1f), fontSize = MumchitType.Body1, fontWeight = FontWeight.Medium)
                        UiIcon(if (open == i) MIcon.Minus else MIcon.Plus, MumchitColors.FgSecondary, size = 18.dp)
                    }
                    if (open == i) {
                        Gap(8)
                        Text(answers.getOrElse(i) { "" }, fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary)
                    }
                }
            }
            UiSectionDivider()
            UiSwitchRow(stringResource(R.string.support_device), stringResource(R.string.support_device_detail), withDevice) { withDevice = it }
        }
        BottomArea {
            UiButton(stringResource(R.string.support_mail), { choosing = true })
        }
    }
    if (choosing) {
        val topics = SupportTopic.entries
        val names = topics.map { stringResource(it.label) }
        UiOptionSheet(
            stringResource(R.string.support_topic_title), null, names, selected = 0,
            saveLabel = stringResource(R.string.support_write), onDismiss = { choosing = false },
        ) { i ->
            choosing = false
            val start = if (topics[i] == SupportTopic.IDEA) ideaBody else ""
            val end = if (withDevice) "\n\n\n---\n$deviceLine" else ""
            context.sendMail(context.getString(R.string.support_subject, names[i]), start + end)
        }
    }
}

/** 문의 항목. 고른 이름이 메일 제목에 들어가요. */
private enum class SupportTopic(@param:StringRes val label: Int) {
    QUESTION(R.string.support_topic_question),
    PROBLEM(R.string.support_topic_problem),
    IDEA(R.string.support_topic_idea),
    OTHER(R.string.support_topic_other),
}

/** 받는 주소와 제목을 채워 메일 앱을 열어요. 메일 앱이 없으면 주소를 복사해서 다른 곳에서 보낼 수 있게 해요. */
private fun Context.sendMail(subject: String, body: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(LegalLinks.SUPPORT_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { startActivity(intent) }.onFailure {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("email", LegalLinks.SUPPORT_EMAIL))
        Toast.makeText(this, getString(R.string.support_address_copied, LegalLinks.SUPPORT_EMAIL), Toast.LENGTH_LONG).show()
    }
}

/** VersionInfo: 현재 버전과 업데이트, 오픈소스 라이선스. 최신인지 알 수 없을 때만 Play 스토어에서 직접 확인하는 줄을 보여줘요. */
@Composable
fun VersionInfoScreen(onBack: () -> Unit, versionName: String) {
    val context = LocalContext.current
    val update = rememberUpdateState()
    val names = stringArrayResource(R.array.oss_names)
    val licenses = stringArrayResource(R.array.oss_licenses)
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.version))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(16.dp)).background(MumchitColors.Gray50).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.app_name_mumchit), fontSize = MumchitType.Title2, fontWeight = FontWeight.Bold)
                Gap(4)
                Text(stringResource(R.string.version_now, versionName), fontSize = MumchitType.Body2, color = MumchitColors.FgSecondary)
                when (update) {
                    UpdateState.AVAILABLE -> {
                        Gap(12)
                        Text(stringResource(R.string.update_available), fontSize = MumchitType.Body1, fontWeight = FontWeight.Bold, color = MumchitColors.SkyText)
                        Gap(16)
                        UiButton(stringResource(R.string.update_do), { context.openPlayStore() })
                    }
                    UpdateState.LATEST -> {
                        Gap(12)
                        Text(stringResource(R.string.update_latest), fontSize = MumchitType.Body1, fontWeight = FontWeight.Medium)
                    }
                    UpdateState.UNKNOWN -> Unit
                }
            }
            if (update == UpdateState.UNKNOWN) UiListRow(stringResource(R.string.version_check), onClick = { context.openPlayStore() })
            UiSectionDivider()
            Text(stringResource(R.string.oss_title), Modifier.padding(horizontal = 16.dp).semantics { heading() },
                fontSize = MumchitType.Title3, fontWeight = FontWeight.Bold)
            Gap(8)
            names.forEachIndexed { i, n -> UiListRow(n, licenses.getOrElse(i) { "" }) }
            Gap(16)
        }
    }
}

/**
 * BatteryGuide: 휴대폰이 멈칫을 멈추지 않게 하는 방법. 제조사마다 메뉴 이름이 달라서 고를 수 있게 해요.
 * 앱이 직접 예외를 요청하는 방식은 Play 정책상 쓰지 않아요.
 */
@Composable
fun BatteryGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val brands = listOf(
        "samsung" to R.array.battery_steps_samsung,
        "xiaomi" to R.array.battery_steps_xiaomi,
        "other" to R.array.battery_steps_other,
    )
    val detected = Build.MANUFACTURER.lowercase().let { m ->
        when {
            m.contains("samsung") -> "samsung"
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> "xiaomi"
            else -> "other"
        }
    }
    var brand by remember { mutableStateOf(detected) }
    val brandNames = mapOf("samsung" to R.string.brand_samsung, "xiaomi" to R.string.brand_xiaomi, "other" to R.string.brand_other)
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.battery_guide_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            UiPageHeading(stringResource(R.string.battery_guide_heading), stringResource(R.string.battery_guide_sub))
            Gap(8)
            UiSectionLabel(stringResource(R.string.battery_my_phone))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                brands.forEach { (key, _) ->
                    UiSelectCard(stringResource(brandNames.getValue(key)), { brand = key }, on = brand == key, mode = SelectMode.RADIO)
                }
            }
            UiSectionDivider()
            UiSectionLabel(stringResource(R.string.battery_steps))
            val steps = stringArrayResource(brands.first { it.first == brand }.second)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                steps.forEachIndexed { i, s ->
                    Row {
                        UiStepNumber(i + 1)
                        Text(s, fontSize = MumchitType.Body2)
                    }
                }
            }
            Gap(16)
        }
        BottomArea {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UiButton(stringResource(R.string.battery_open_app_info), {
                    runCatching {
                        context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                })
                UiButton(stringResource(R.string.battery_open_list), {
                    runCatching {
                        context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }, variant = ButtonVariant.WEAK)
            }
        }
    }
}
