package app.mumchit.feature.account

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.mumchit.core.account.AccountConfig
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.data.Event
import app.mumchit.core.data.Track
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 푸시 준비. google-services.json 없이 설정값으로 Firebase를 켜요. 값이 없으면 아무것도 하지 않아요. */
object Push {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    const val CH_CHALLENGE = "challenge"
    const val CH_CHEER = "cheer"
    const val CH_SYSTEM = "system"
    /** 알림을 눌러 열었을 때 어떤 알림이었는지 */
    const val EXTRA_TYPE = "push_type"

    fun init(context: Context) {
        createChannels(context)
        if (!AccountConfig.pushReady) return
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                .setProjectId(AccountConfig.firebaseProjectId)
                .setApplicationId(AccountConfig.firebaseAppId)
                .setApiKey(AccountConfig.firebaseApiKey)
                .setGcmSenderId(AccountConfig.firebaseSenderId)
                .build())
        }
        // FID 방식: register()는 값을 돌려주지 않고, PushService.onRegistered로 설치 ID가 와요.
        FirebaseMessaging.getInstance().register()
    }

    /** 알림 채널(개발 스펙 8.3). 엔진 채널은 잠시 쉬기 알림을 만들 때 더해요. 다시 부르면 이름만 지금 언어로 바뀌어요. */
    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_CHALLENGE, context.getString(R.string.ch_challenge), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_CHEER, context.getString(R.string.ch_cheer), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_SYSTEM, context.getString(R.string.ch_system), NotificationManager.IMPORTANCE_DEFAULT))
    }
}

/** 데이터 메시지를 받아 앱이 문구를 만들어 띄워요(닉네임과 님 규칙을 앱에서 맞춰요). */
class PushService : FirebaseMessagingService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Firebase 설치 ID(FID)가 정해지거나 바뀌면 와요. 서버는 이 값으로 알림을 보내요. */
    override fun onRegistered(installationId: String) {
        scope.launch { AccountRepository.get(applicationContext).updateFcmToken(installationId) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val type = data["type"] ?: return
        when (type) {
            "other_device_login" -> {
                // 방금 로그인한 이 휴대폰에도 같은 알림이 와요. 물러난 휴대폰에서만 알려요.
                scope.launch { if (AccountRepository.get(applicationContext).markOtherDevice(data["device_id"])) showPush(type, data) }
                return
            }
            // 허락 결과와 도전 상태는 바로 새로 받아서 엔진이 알게 해요.
            "unlock_approved", "unlock_denied", "challenge_started", "challenge_scheduled", "challenge_result", "challenge_void" ->
                WorkManager.getInstance(applicationContext).enqueue(OneTimeWorkRequestBuilder<DayCountWorker>().build())
        }
        showPush(type, data)
    }

    private fun showPush(type: String, data: Map<String, String>) {
        PushText.build(applicationContext, type, data)?.let { (channel, title, body) -> show(type, channel, title, body, data["notify_id"]) }
    }

    /** 서버가 같은 알림([notifyId])을 다시 보내면 새로 쌓지 않고 그 자리를 바꿔요. */
    private fun show(type: String, channel: String, title: String, body: String, notifyId: String?) {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        val launch = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.putExtra(Push.EXTRA_TYPE, type) ?: return
        // 요청 번호가 같으면 나중 알림의 종류가 먼저 온 알림까지 바꿔요.
        val pi = PendingIntent.getActivity(this, type.hashCode(), launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, channel)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(notifyId, if (notifyId == null) System.currentTimeMillis().toInt() else 0, n)
            Track.log(Event.PUSH_SHOWN, "type" to type)
        } catch (_: SecurityException) {
            // 알림 권한이 없으면 홈 상단에 받은 요청을 보여줘요(개발 스펙 8.3).
        }
    }
}

/** 푸시 종류별 문구. 서비스가 다른 사용자를 부를 땐 님을 붙여요. */
object PushText {
    fun build(c: Context, type: String, d: Map<String, String>): Triple<String, String, String>? {
        val name = d["actor_nickname"] ?: c.getString(R.string.push_someone)
        val app = c.getString(R.string.app_name_for_naver)
        return when (type) {
            "challenge_received" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_received, name, d["days"] ?: ""))
            "challenge_accepted" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_accepted, name))
            "challenge_declined" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_declined, name))
            "challenge_scheduled" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_scheduled))
            "challenge_started" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_started))
            "challenge_result" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_result, d["days"] ?: ""))
            "challenge_ready" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_ready, d["count"] ?: ""))
            "challenge_removed" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_removed, name))
            "guardian_asked" -> Triple(Push.CH_SYSTEM, app, c.getString(R.string.push_guardian_asked))
            "challenge_canceled" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_canceled))
            "challenge_void", "challenge_expired" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_challenge_ended))
            "member_forfeited", "member_left" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_member_left, name))
            "unlock_request" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_unlock_request, name))
            "unlock_approved" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_unlock_approved))
            "unlock_denied" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_unlock_denied))
            "unlock_expired" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_unlock_expired))
            "opponent_off" -> Triple(Push.CH_CHALLENGE, app, c.getString(R.string.push_opponent_off, name))
            "cheer" -> Triple(Push.CH_CHEER, app, c.getString(R.string.push_cheer, name))
            "friend_joined" -> Triple(Push.CH_SYSTEM, app, c.getString(R.string.push_friend_joined, name))
            "other_device_login" -> Triple(Push.CH_SYSTEM, app, c.getString(R.string.push_other_device))
            "export_ready" -> Triple(Push.CH_SYSTEM, app, c.getString(R.string.push_export_ready))
            "trial_ending" -> Triple(Push.CH_SYSTEM, app, c.getString(R.string.push_trial_ending))
            else -> null
        }
    }
}
