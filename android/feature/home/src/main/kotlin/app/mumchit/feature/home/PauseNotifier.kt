package app.mumchit.feature.home

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.mumchit.core.data.PauseState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 잠시 쉬는 동안 위에 "오후 4:20까지 쉬는 중"을 띄워요(개발 스펙 9.5). 시간이 끝나면 저절로 사라져요. */
object PauseNotifier {
    private const val CHANNEL = "engine"
    private const val ID = 4201

    fun show(context: Context, pause: PauseState) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.ch_engine), NotificationManager.IMPORTANCE_LOW))
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
        val pi = PendingIntent.getActivity(context, ID, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val until = SimpleDateFormat("a h:mm", Locale.KOREAN).format(Date(pause.untilWall))
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .setContentTitle(context.getString(R.string.pause_notif_title, until))
            .setContentText(context.getString(R.string.pause_notif_body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(pause.durationMs)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID, n)
        } catch (_: SecurityException) {
            // 알림 권한이 없으면 홈의 쉬는 중 화면으로만 알려요.
        }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
