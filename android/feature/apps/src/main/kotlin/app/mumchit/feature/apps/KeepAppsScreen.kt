package app.mumchit.feature.apps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Settings
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.design.ButtonVariant
import app.mumchit.core.design.Gap
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.SelectMode
import app.mumchit.core.design.UiButton
import app.mumchit.core.design.UiSelectCard
import kotlinx.coroutines.launch
import app.mumchit.core.data.Event
import app.mumchit.core.data.Track

/**
 * PlusExpired: 한도가 줄어 남길 앱을 골라요(overflow choose). 고르기 전까지는 모든 앱이 그대로 멈칫해요.
 * 도전 중인 앱은 도전이 끝날 때까지 빠지지 않고 한도에 세지 않아요.
 */
@Composable
fun KeepAppsScreen(limit: Int, onPlus: () -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val store = remember { SettingsStore(context) }
    val scope = rememberCoroutineScope()
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val settings by store.settings.collectAsState(initial = Settings())
    var keep by remember { mutableStateOf(emptySet<String>()) }
    val choosable = apps.filter { it.enabled && it.pkg !in settings.challengeApps }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Gap(24)
            Text(stringResource(R.string.keep_title, limit), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp)
            Gap(6)
            Text(stringResource(R.string.keep_body, limit), fontSize = 14.sp, color = MumchitColors.FgSecondary)
            Gap(16)
            apps.filter { it.enabled && it.pkg in settings.challengeApps }.forEach { a ->
                UiSelectCard(a.label, {}, detail = stringResource(R.string.keep_in_challenge), on = true, mode = SelectMode.CHECK, disabled = true,
                    modifier = Modifier.padding(vertical = 4.dp))
            }
            choosable.forEach { a ->
                val on = a.pkg in keep
                UiSelectCard(a.label, { keep = if (on) keep - a.pkg else if (keep.size < limit) keep + a.pkg else keep },
                    on = on, mode = SelectMode.CHECK, disabled = !on && keep.size >= limit, modifier = Modifier.padding(vertical = 4.dp))
            }
            Gap(8)
            Text(stringResource(R.string.keep_note), fontSize = 13.sp, color = MumchitColors.FgTertiary)
        }
        Column(Modifier.padding(16.dp)) {
            UiButton(stringResource(R.string.keep_confirm, keep.size), {
                scope.launch {
                    val off = choosable.filter { it.pkg !in keep }
                    off.forEach { db.restrictedApps().upsert(it.copy(enabled = false)) }
                    Track.log(Event.APP_REMOVE, "count" to off.size)
                }
            }, enabled = keep.size == minOf(limit, choosable.size))
            Box(Modifier.padding(top = 4.dp)) { UiButton(stringResource(R.string.keep_plus), onPlus, variant = ButtonVariant.GHOST, large = false) }
        }
    }
}
