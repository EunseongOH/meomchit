package app.mumchit.feature.apps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.engine.TypeToConfirm
import kotlinx.coroutines.launch
import app.mumchit.core.data.Event
import app.mumchit.core.data.Track

/**
 * LoosenConfirm: 앱 제한 끄기. 엄격 모드와 상관없이 언제나 긴 문장을 따라 써요.
 * 끄면 제한 목록과 시간대에서 빠지고, 시도 기록은 그대로 남아요.
 */
@Composable
fun LoosenConfirmScreen(pkg: String, onBack: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val app by db.restrictedApps().observe(pkg).collectAsState(initial = null)
    val label = app?.label ?: return
    TypeToConfirm(
        title = stringResource(R.string.loosen_title, label),
        body = stringResource(R.string.loosen_body),
        target = stringResource(R.string.loosen_sentence, label),
        confirmLabel = stringResource(R.string.loosen_confirm),
        onBack = onBack,
        onConfirm = {
            scope.launch {
                db.timeWindows().deleteFor(pkg)
                db.restrictedApps().delete(pkg)
                Track.log(Event.APP_REMOVE, "count" to 1)
                onDone()
            }
        },
    )
}
