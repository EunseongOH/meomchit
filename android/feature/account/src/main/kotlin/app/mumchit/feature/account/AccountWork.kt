package app.mumchit.feature.account

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.mumchit.core.account.AccountConfig
import app.mumchit.core.account.AccountRepository
import app.mumchit.core.data.BackupCodec
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.SettingsStore
import app.mumchit.engine.AccessibilityStatus
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** 계정 관련 주기 작업. 서버가 실패해도 멈칫 기능에는 영향이 없어요. */
object AccountWork {
    private const val HEARTBEAT = "heartbeat"
    private const val BACKUP = "daily_backup"
    private const val DAY_COUNT = "day_count"

    fun schedule(context: Context) {
        if (!AccountConfig.serverReady) return
        val wm = WorkManager.getInstance(context)
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        // 도전이 없을 때 주기(6시간). 도전 중 15분 주기는 5단계에서 바꿔요(개발 스펙 8.2).
        wm.enqueueUniquePeriodicWork(HEARTBEAT, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<HeartbeatWorker>(6, TimeUnit.HOURS).setConstraints(online).build())
        // 도전 앱 하루 횟수 올리기(15분, 개발 스펙 8.2의 5분 모으기는 WorkManager 최소 주기라 15분이에요)
        wm.enqueueUniquePeriodicWork(DAY_COUNT, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DayCountWorker>(15, TimeUnit.MINUTES).setConstraints(online).build())
        // 하루에 한 번, 와이파이에서만
        val wifi = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build()
        wm.enqueueUniquePeriodicWork(BACKUP, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).setConstraints(wifi).build())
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

/** 도전 목록을 새로 받아 도전 앱을 맞추고, 진행 중 도전의 하루 횟수를 올려요. */
class DayCountWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = AccountRepository.get(applicationContext)
        if (!repo.isLoggedIn || repo.otherDevice.first()) return Result.success()
        return runCatching { app.mumchit.core.account.ChallengeRepository.get(applicationContext).uploadDayCounts() }
            .fold({ Result.success() }, { Result.retry() })
    }
}
