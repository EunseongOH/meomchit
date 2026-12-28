package app.mumchit.feature.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.Event
import app.mumchit.core.data.InstalledApp
import app.mumchit.core.data.InstalledApps
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.Track
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.UiAppIcon
import app.mumchit.core.design.UiAppInitial
import app.mumchit.core.design.UiCallout
import app.mumchit.core.design.UiCheckbox
import app.mumchit.core.design.UiTopNav
import app.mumchit.core.model.entitlement.Feature
import app.mumchit.core.model.entitlement.GateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AppAdd: 제한할 앱 편집(홈에서). 더하기는 바로, 빼기는 LoosenConfirm을 거쳐요.
 * 새로 더한 앱은 처음 고른 앱의 규칙과 방식을 따라가요.
 */
@Composable
fun AppAddScreen(onBack: () -> Unit, onRemove: (String) -> Unit, onPlus: () -> Unit = {}) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val gate = remember { EntitlementRepository.get(context).gate() }
    val scope = rememberCoroutineScope()
    val restricted by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    var installed by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { installed = withContext(Dispatchers.IO) { InstalledApps.list(context) } }

    val restrictedPkgs = restricted.map { it.pkg }.toSet()
    val challengeApps = remember { app.mumchit.core.data.SettingsStore(context) }.settings
        .collectAsState(initial = app.mumchit.core.data.Settings()).value.challengeApps
    // 도전으로 더해진 앱은 한도에 세지 않아요(기능 명세 8장).
    val counted = restricted.count { it.enabled && it.pkg !in challengeApps }
    val limit = gate.limitOf(Feature.RESTRICTED_APPS)
    val atLimit = gate.check(Feature.RESTRICTED_APPS, counted) is GateResult.AtLimit
    val shown = installed.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareByDescending<InstalledApp> { it.pkg in restrictedPkgs }.thenByDescending { it.dailyAvgMinutes ?: -1 })

    Column(Modifier.fillMaxSize()) {
        UiTopNav(onBack = onBack, title = stringResource(R.string.add_title))
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text(stringResource(R.string.add_search)) }, singleLine = true)
        Row(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 4.dp)) {
            Text(stringResource(R.string.add_sort), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MumchitColors.FgTertiary, modifier = Modifier.weight(1f))
            if (limit != null) Text(stringResource(R.string.add_count, counted, limit), fontSize = 13.sp, color = MumchitColors.FgSecondary)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.pkg }) { app ->
                val on = app.pkg in restrictedPkgs
                val disabled = !on && atLimit
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !disabled) {
                        if (on) onRemove(app.pkg) else scope.launch {
                            val template = restricted.firstOrNull()
                            db.restrictedApps().upsert(
                                template?.copy(pkg = app.pkg, label = app.label, addedAt = System.currentTimeMillis(), windowMode = RestrictedAppEntity.WINDOW_ALWAYS)
                                    ?: RestrictedAppEntity(pkg = app.pkg, label = app.label),
                            )
                            Track.log(Event.APP_ADD, "count" to restricted.size + 1)
                        }
                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UiAppIcon(app.pkg, app.label)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (disabled) MumchitColors.Disabled else MumchitColors.Fg)
                        val detail = AppLanguage.join(LocalContext.current, listOfNotNull(
                            if (on) stringResource(R.string.add_restricted) else null,
                            app.dailyAvgMinutes?.let { usageText(it) },
                        ))
                        if (detail.isNotEmpty()) Text(detail, fontSize = 13.sp, color = MumchitColors.FgTertiary)
                    }
                    UiCheckbox(on, round = false, disabled = disabled)
                }
            }
            item {
                if (atLimit && limit != null) {
                    Column(Modifier.padding(16.dp).clickable(onClick = onPlus)) {
                        UiCallout(stringResource(R.string.add_more_title), stringResource(R.string.add_more_body, limit), brand = true)
                    }
                }
                Text(stringResource(R.string.add_note), fontSize = 13.sp, color = MumchitColors.FgTertiary, modifier = Modifier.padding(16.dp))
                Gap(16)
            }
        }
    }
}

@Composable
internal fun usageText(min: Int): String = when {
    min >= 60 && min % 60 != 0 -> stringResource(R.string.usage_hm, min / 60, min % 60)
    min >= 60 -> stringResource(R.string.usage_h, min / 60)
    else -> stringResource(R.string.usage_m, min)
}
