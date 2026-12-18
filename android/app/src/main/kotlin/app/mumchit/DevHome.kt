package app.mumchit

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import kotlinx.coroutines.launch

/**
 * 2단계 확인용 임시 홈. 3단계에서 온보딩과 진짜 홈으로 바꿔요.
 * 테스트할 앱을 제한 목록에 넣고, 접근성 설정을 열고, 오늘 시도 기록을 봐요.
 */
@Composable
fun DevHome() {
    val context = LocalContext.current
    val db = remember { MumchitDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val apps by db.restrictedApps().observeAll().collectAsState(initial = emptyList())
    val runtime = remember { app.mumchit.engine.EngineRuntime.get(context) }
    val attempts by remember { db.attempts().observeDay(runtime.todayKey()) }.collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("개발용 화면 (2단계)", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Button(onClick = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }, modifier = Modifier.fillMaxWidth()) { Text("접근성 설정 열기") }

        Text("테스트 앱 넣기", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SAMPLES.forEach { (pkg, label) ->
                OutlinedButton(onClick = {
                    scope.launch { db.restrictedApps().upsert(RestrictedAppEntity(pkg = pkg, label = label)) }
                }) { Text(label) }
            }
        }

        Text("제한한 앱", fontWeight = FontWeight.Bold)
        apps.forEach { a ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.label)
                    Text(
                        if (a.rule == RestrictedAppEntity.RULE_EVERY) "열 때마다" else "${a.freeN}번까지 그냥 열기",
                        fontSize = 12.sp,
                    )
                }
                OutlinedButton(onClick = {
                    val next = if (a.rule == RestrictedAppEntity.RULE_EVERY) RestrictedAppEntity.RULE_N_FREE else RestrictedAppEntity.RULE_EVERY
                    scope.launch { db.restrictedApps().upsert(a.copy(rule = next)) }
                }) { Text("규칙 바꾸기") }
                Switch(checked = a.method == RestrictedAppEntity.METHOD_MEDITATION, onCheckedChange = { on ->
                    val m = if (on) RestrictedAppEntity.METHOD_MEDITATION else RestrictedAppEntity.METHOD_TYPING
                    scope.launch { db.restrictedApps().upsert(a.copy(method = m)) }
                })
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("오늘 시도 ${attempts.size}번", fontWeight = FontWeight.Bold)
        LazyColumn {
            items(attempts, key = { it.id }) { t ->
                Text("${t.pkg.substringAfterLast('.')}  ${t.outcome}  ${t.method ?: ""}", fontSize = 13.sp)
            }
        }
    }
}

private val SAMPLES = listOf(
    "com.instagram.android" to "인스타그램",
    "com.google.android.youtube" to "유튜브",
    "com.android.chrome" to "크롬",
)
