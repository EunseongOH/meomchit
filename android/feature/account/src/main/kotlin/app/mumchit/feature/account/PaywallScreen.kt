package app.mumchit.feature.account

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.design.Gap
import app.mumchit.core.design.LegalDoc
import app.mumchit.core.design.LegalDocScreen
import app.mumchit.core.design.Mascot
import app.mumchit.core.design.Mood
import app.mumchit.core.design.MIcon
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiIcon
import app.mumchit.core.design.UiListRow
import app.mumchit.core.design.UiPageHeading
import app.mumchit.core.design.UiSectionLabel
import app.mumchit.core.design.UiSelectCard
import app.mumchit.core.design.UiTextLink
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.entitlement.Feature

/** Paywall: 멈칫 플러스. 무료 한도는 앱 기본값의 Gate에서 읽어요. */
@Composable
fun PaywallScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val under14 by remember { app.mumchit.core.account.AccountRepository.get(context).under14 }.collectAsState(initial = false)
    if (under14) {
        // 보호자 동의로 가입한 만 14세 미만에게는 유료 상품을 보여주지 않아요.
        Column(Modifier.fillMaxSize()) {
            UiTopNav(onBack = onBack, title = stringResource(R.string.plus_name))
            Text(stringResource(R.string.plus_child), Modifier.weight(1f).padding(16.dp), fontSize = 16.sp, lineHeight = 24.sp)
            Box(Modifier.padding(16.dp)) { UiButton(stringResource(R.string.ok), onBack) }
        }
        return
    }
    val billing = remember { Billing.get(context) }
    val free = remember { EntitlementRepository.get(context).bundledGate() }
    var offers by remember { mutableStateOf<List<PlusOffer>?>(null) }
    var picked by remember { mutableStateOf<PlusOffer?>(null) }
    var done by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var starting by remember { mutableStateOf(false) }
    val failed = stringResource(R.string.purchase_failed)
    LaunchedEffect(Unit) {
        offers = runCatching { billing.offers(AppLanguage.of(context)) }.getOrDefault(emptyList())
        picked = offers?.maxByOrNull { it.product.period.endsWith("Y") } ?: offers?.firstOrNull()
    }
    LaunchedEffect(Unit) {
        billing.events.collect { e ->
            starting = false
            when (e) {
                PurchaseEvent.Done -> done = true
                PurchaseEvent.Failed -> error = failed
                PurchaseEvent.Canceled -> Unit
            }
        }
    }
    var seller by remember { mutableStateOf(false) }
    if (seller) {
        LegalDocScreen(LegalDoc.Commerce) { seller = false }
        return
    }
    if (done) {
        PlusWelcomeScreen(picked, onBack)
        return
    }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.plus_name))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            PlusHeading(stringResource(R.string.plus_head), Mood.CHEER2)
            free.limitOf(Feature.RESTRICTED_APPS)?.let { UiListRow(stringResource(R.string.plus_apps), stringResource(R.string.plus_free_n, it)) }
            free.limitOf(Feature.SENTENCES)?.let { UiListRow(stringResource(R.string.plus_sentences), stringResource(R.string.plus_free_n, it)) }
            free.limitOf(Feature.HISTORY_DAYS)?.let { UiListRow(stringResource(R.string.plus_history), stringResource(R.string.plus_free_weeks, it / 7)) }
            UiListRow(stringResource(R.string.plus_group), stringResource(R.string.plus_group_detail))
            Gap(12)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    offers == null -> Unit
                    offers!!.isEmpty() -> Text(stringResource(R.string.plus_not_ready), fontSize = 14.sp, color = MumchitColors.FgSecondary)
                    else -> {
                        val monthly = offers!!.firstOrNull { it.product.period.endsWith("M") }
                        offers!!.sortedByDescending { it.product.period.endsWith("Y") }.forEach { o ->
                            val yearly = o.product.period.endsWith("Y")
                            val detail = if (yearly && monthly != null && monthly.priceMicros > 0) {
                                val save = 100 - (o.priceMicros * 100 / (monthly.priceMicros * 12)).toInt()
                                val each = o.perMonth
                                if (each != null) stringResource(R.string.plus_yearly_month, each, save) else stringResource(R.string.plus_yearly_detail, save)
                            } else stringResource(R.string.plus_cancel_any)
                            UiSelectCard(stringResource(if (yearly) R.string.plus_year else R.string.plus_month), { picked = o },
                                detail = detail, meta = o.price, on = picked == o, mode = SelectMode.RADIO)
                        }
                    }
                }
                error?.let { Text(it, fontSize = 13.sp, color = MumchitColors.CriticalText) }
            }
        }
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val p = picked
            UiButton(stringResource(if (p?.freeTrial == true) R.string.plus_try else R.string.plus_start), {
                val activity = context.activity() ?: return@UiButton
                if (p != null) { error = null; starting = p.open; billing.buy(activity, p) }
            }, enabled = p != null, loading = starting)
            Gap(8)
            if (p?.freeTrial == true) Text(stringResource(R.string.plus_trial_note, p.product.trialDays), fontSize = 12.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
            // 무료 공개 중에는 자동으로 결제되지 않고, Play에서 관리할 구독도 없어요.
            if (p?.open != true) {
                Text(stringResource(R.string.plus_managed), fontSize = 12.sp, color = MumchitColors.FgTertiary, textAlign = TextAlign.Center)
                UiTextLink(stringResource(R.string.plus_manage), {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                })
            }
            // 일본에서는 사기 전에 판매자와 판매 조건을 볼 수 있어야 해요(특정상거래법)
            if (AppLanguage.of(context) == AppLanguage.JAPANESE) UiTextLink(stringResource(app.mumchit.core.design.R.string.legal_commerce), { seller = true })
        }
    }
}

/** 플러스 화면의 큰 제목. 글은 다른 화면처럼 왼쪽 선에 맞추고, 쉼이는 오른쪽 여백에 있어요. */
@Composable
private fun PlusHeading(title: String, mood: Mood, sub: String? = null) {
    Row(Modifier.fillMaxWidth()) {
        UiPageHeading(title, sub, Modifier.weight(1f))
        // 그림 양옆에 16dp쯤 빈 자리가 있어서, 여백을 더하지 않아도 쉼이의 오른쪽 끝이 본문 선에 맞아요.
        Mascot(mood, 104)
    }
}

/** PlusWelcome: 플러스 시작 */
@Composable
fun PlusWelcomeScreen(offer: PlusOffer?, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Mascot(Mood.CHEER, 150)
        Gap(16)
        Text(stringResource(R.string.welcome_title), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (offer?.open == true) {
            Gap(8)
            Text(stringResource(R.string.welcome_open), fontSize = 14.sp, lineHeight = 22.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
        }
        if (offer?.freeTrial == true) {
            Gap(6)
            Text(stringResource(R.string.welcome_trial, offer.product.trialDays), fontSize = 14.sp, color = MumchitColors.FgSecondary, textAlign = TextAlign.Center)
        }
        Gap(24)
        Box(Modifier.padding(horizontal = 16.dp)) { UiButton(stringResource(R.string.ok), onDone) }
    }
}

/** SubscriptionManage: 무료 공개로 쓰는 중일 때. 지금 쓸 수 있는 기능을 보여줘요. */
@Composable
private fun OpenPlanScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.sub_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            PlusHeading(stringResource(R.string.open_active), Mood.CHEER, stringResource(R.string.open_note))
            Gap(12)
            UiSectionLabel(stringResource(R.string.open_features))
            listOf(R.string.plus_apps, R.string.plus_sentences, R.string.plus_history, R.string.plus_group).forEach {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    UiIcon(MIcon.Check, MumchitColors.Control, size = 20.dp)
                    Text(stringResource(it), Modifier.padding(start = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** SubscriptionManage: 구독 중일 때 설정의 멈칫 플러스 줄. 결제와 해지는 스토어에서 해요(기능 명세 9.1). */
@Composable
fun SubscriptionManageScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val entitlements by remember { EntitlementRepository.get(context).current }.collectAsState()
    if (entitlements.openFree) {
        OpenPlanScreen(onBack)
        return
    }
    val until = entitlements.validUntil?.let { runCatching { kotlin.time.Instant.parse(it) }.getOrNull() }
    val date = until?.let {
        AppLanguage.format(context, "yMMMd", java.util.Date(it.toEpochMilliseconds()))
    }
    var restored by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.sub_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            PlusHeading(stringResource(R.string.sub_active), Mood.CHEER, date?.let { stringResource(R.string.sub_until, it) })
            UiListRow(stringResource(R.string.sub_manage_play), stringResource(R.string.sub_manage_play_detail), onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            })
            UiListRow(stringResource(R.string.sub_restore), stringResource(R.string.sub_restore_detail), onClick = {
                Billing.get(context).restore(); restored = true
            })
            if (restored) Text(stringResource(R.string.sub_restore_started), Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = MumchitColors.FgSecondary)
            Gap(8)
            Text(stringResource(R.string.sub_note), Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = MumchitColors.FgSecondary)
        }
    }
}
