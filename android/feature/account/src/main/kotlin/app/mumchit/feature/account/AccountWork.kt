package app.mumchit.feature.account

import android.content.Context
import android.net.Uri
import android.os.PowerManager
import android.provider.DocumentsContract
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.mumchit.core.account.AccountConfig
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.account.EventUpload
import app.mumchit.core.data.BackupCodec
import app.mumchit.core.data.ExportZip
import app.mumchit.core.data.InstalledApps
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import app.mumchit.core.model.dayKey
import app.mumchit.engine.AccessibilityStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlinx.datetime.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

/** 계정 관련 주기 작업. 서버가 실패해도 멈칫 기능에는 영향이 없어요. */
object AccountWork {
    private const val HEARTBEAT = "heartbeat"
    private const val BACKUP = "daily_backup"
    private const val DAY_COUNT = "day_count"
    private const val EVENTS = "events"
    private const val EVENTS_NOW = "events_now"

    fun schedule(context: Context) {
        if (!AccountConfig.serverReady) return
        val wm = WorkManager.getInstance(context)
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        // 도전이 없을 때 주기(6시간). 도전 중에는 DayCountWorker가 15분마다 같이 보내요(개발 스펙 8.2).
        wm.enqueueUniquePeriodicWork(HEARTBEAT, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<HeartbeatWorker>(6, TimeUnit.HOURS).setConstraints(online).build())
        // 도전 앱 하루 횟수 올리기(15분, 개발 스펙 8.2의 5분 모으기는 WorkManager 최소 주기라 15분이에요)
        wm.enqueueUniquePeriodicWork(DAY_COUNT, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DayCountWorker>(15, TimeUnit.MINUTES).setConstraints(online).build())
        wm.enqueueUniquePeriodicWork(EVENTS, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<EventsWorker>(6, TimeUnit.HOURS).setConstraints(online).build())
        // 하루에 한 번, 와이파이에서만
        val wifi = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build()
        wm.enqueueUniquePeriodicWork(BACKUP, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).setConstraints(wifi).build())
    }

    /** 앱에서 나갈 때 모아 둔 이용 기록을 보내요. 바로 지우는 이용자의 마지막 기록도 놓치지 않게요. */
    fun sendEvents(context: Context) {
        if (!AccountConfig.serverReady) return
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(context).enqueueUniqueWork(EVENTS_NOW, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<EventsWorker>().setConstraints(online).build())
    }
}

/** 하루에 한 번 지금 상태를 남기고, 모아 둔 이용 기록을 보내요. */
class EventsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { dailyState() }
        return if (EventUpload.send(applicationContext)) Result.success() else Result.retry()
    }

    private suspend fun dailyState() {
        val s = SettingsStore(applicationContext).settings.first()
        if (!s.onboardingDone) return
        val db = MumchitDatabase.get(applicationContext)
        val apps = db.restrictedApps().observeAll().first().filter { it.enabled }
        val accessibility = AccessibilityStatus.isEnabled(applicationContext)
        val usage = InstalledApps.hasUsageAccess(applicationContext)
        val notifications = NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
        val battery = applicationContext.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(applicationContext.packageName)
        Track.permissions("accessibility" to accessibility, "usage" to usage, "notifications" to notifications, "battery" to battery)
        Track.daily(
            dayKey(Clock.System.now(), TimeZone.of(s.zoneId), s.dayStartMin).toString(),
            "apps" to apps.size,
            "rule_every" to apps.count { it.rule == RestrictedAppEntity.RULE_EVERY },
            "typing" to apps.count { it.method != RestrictedAppEntity.METHOD_MEDITATION },
            "meditation" to apps.count { it.method != RestrictedAppEntity.METHOD_TYPING },
            "windows" to apps.count { it.windowMode == RestrictedAppEntity.WINDOW_WINDOWS },
            "sentences" to db.sentences().observeAll().first().size,
            "challenges" to s.challengeApps.size,
            "strict" to s.strictMode,
            "accessibility" to accessibility, "usage" to usage, "notifications" to notifications, "battery" to battery,
        )
    }
}

class HeartbeatWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = AccountRepository.get(applicationContext)
        if (!repo.isLoggedIn) return Result.success()
        return runCatching { repo.heartbeat(AccessibilityStatus.isEnabled(applicationContext)) }
            .fold({ Result.success() }, { Result.retry() })
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = AccountRepository.get(applicationContext)
        if (!repo.isLoggedIn || !repo.autoBackup.first() || repo.otherDevice.first()) return Result.success()
        return runCatching { Backups.upload(applicationContext) }.fold({ Result.success() }, { Result.retry() })
    }
}

/** 백업 올리기와 불러오기. 화면과 작업이 같이 써요. */
object Backups {
    suspend fun upload(context: Context) {
        val file = BackupCodec.export(MumchitDatabase.get(context), SettingsStore(context))
        AccountRepository.get(context).uploadBackup(BackupCodec.encode(file), file.dayCount, file.apps.size)
    }

    suspend fun restore(context: Context) {
        val bytes = AccountRepository.get(context).downloadBackup()
        BackupCodec.restore(MumchitDatabase.get(context), SettingsStore(context), BackupCodec.decode(bytes))
        app.mumchit.engine.EngineRuntime.get(context).invalidateCounts()
    }
}

/** 내 정보 파일 저장하기: 서버 파일에 이 휴대폰 기록을 더해 고른 자리에 써요. */
object Exports {
    suspend fun save(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        try {
            val phone = BackupCodec.export(MumchitDatabase.get(context), SettingsStore(context))
            val bytes = ExportZip.withPhoneRecords(AccountRepository.get(context).downloadExport(), phone)
            (context.contentResolver.openOutputStream(uri) ?: throw IOException("no stream")).use { it.write(bytes) }
        } catch (e: Exception) {
            // 자리를 먼저 골라서 빈 파일이 남아 있어요. 지울 수 있으면 지워요.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            throw e
        }
    }
}

/** 도전 목록을 새로 받아 도전 앱을 맞추고, 진행 중 도전의 하루 횟수와 살아 있음 신호를 올려요. */
class DayCountWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = AccountRepository.get(applicationContext)
        if (!repo.isLoggedIn) return Result.success()
        // 물러난 기기로 잘못 표시됐을 수 있어서 서버에 다시 물어봐요. 기록 기기가 맞으면 표시가 지워져요.
        if (repo.otherDevice.first()) {
            runCatching { repo.heartbeat(AccessibilityStatus.isEnabled(applicationContext)) }
            if (repo.otherDevice.first()) return Result.success()
        }
        val upload = runCatching { app.mumchit.core.account.ChallengeRepository.get(applicationContext).uploadDayCounts() }
        // 도전 중이거나 시작을 기다리는 중이면 15분마다 살아 있음 신호를 보내요. 서버는 2시간 조용하면 꺼진 것으로 봐요.
        val inChallenge = SettingsStore(applicationContext).settings.first().challengeApps.isNotEmpty()
        val alive = !inChallenge || runCatching { repo.heartbeat(AccessibilityStatus.isEnabled(applicationContext)) }.isSuccess
        return if (upload.isSuccess && alive) Result.success() else Result.retry()
    }
}
