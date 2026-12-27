package app.mumchit.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mumchit.core.design.MumchitColors
import app.mumchit.core.design.MumchitType
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability

/** 새 버전이 있는지. 인터넷이 없거나 Play 스토어로 설치하지 않은 앱은 알 수 없어요. */
enum class UpdateState { UNKNOWN, LATEST, AVAILABLE }

internal object AppUpdate {
    /** 설정과 버전 정보가 같은 값을 봐요. 화면을 오갈 때 안내가 깜빡이지 않아요. */
    var state by mutableStateOf(UpdateState.UNKNOWN)
        private set

    fun check(context: Context) {
        runCatching {
            AppUpdateManagerFactory.create(context.applicationContext).appUpdateInfo.addOnCompleteListener { task ->
                state = nextUpdateState(state, if (task.isSuccessful) task.result.updateAvailability() else UpdateAvailability.UNKNOWN)
            }
        }
    }
}

/** 새 버전이 있다고 한 번 확인했으면, 그 뒤에 확인하지 못해도 안내를 그대로 둬요. */
internal fun nextUpdateState(now: UpdateState, availability: Int): UpdateState = when (availability) {
    UpdateAvailability.UPDATE_AVAILABLE, UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> UpdateState.AVAILABLE
    UpdateAvailability.UPDATE_NOT_AVAILABLE -> UpdateState.LATEST
    else -> if (now == UpdateState.AVAILABLE) now else UpdateState.UNKNOWN
}

/** 화면에 들어올 때와 Play 스토어에서 돌아올 때마다 다시 확인해요. */
@Composable
internal fun rememberUpdateState(): UpdateState {
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        AppUpdate.check(context)
        onPauseOrDispose { }
    }
    return AppUpdate.state
}

/** Play 스토어 앱의 멈칫 페이지를 열어요. 스토어 앱이 없으면 웹 페이지로 열어요. */
internal fun Context.openPlayStore() {
    runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
            .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { openUrl("https://play.google.com/store/apps/details?id=$packageName") }
}

/** 설정 맨 위의 새 버전 안내. 새 버전이 있을 때만 보여요. */
@Composable
internal fun UpdateBanner(onUpdate: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)).background(MumchitColors.SelectedBg)
            .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.update_available), fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.update_where), fontSize = MumchitType.Caption1, color = MumchitColors.FgSecondary)
        }
        // UiButton은 폭을 가득 채워서, 글 옆에 놓는 작은 버튼은 글자만큼만 차지하게 따로 그려요.
        Button(
            onClick = onUpdate,
            modifier = Modifier.heightIn(min = 40.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MumchitColors.NeutralCta, contentColor = MumchitColors.White),
            contentPadding = PaddingValues(horizontal = 16.dp),
            elevation = null,
        ) { Text(stringResource(R.string.update_short), fontSize = MumchitType.Body2, fontWeight = FontWeight.Bold) }
    }
}
