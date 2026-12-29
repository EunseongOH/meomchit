package app.mumchit.core.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** 백업 파일 내용. Room 표와 설정 몇 개를 JSON으로 담아 gzip해요(개발 스펙 8.2). */
@Serializable
data class BackupFile(
    val version: Int = VERSION,
    val createdAt: Long,
    val apps: List<App>,
    val attempts: List<Attempt>,
    val windows: List<Window>,
    val sentences: List<Sentence>,
    val dayStartMin: Int,
    val emergencyPerDay: Int,
    val strictMode: Boolean,
    /** 켜둔 문장 모음. 이 값이 없던 때의 백업은 null이에요. */
    val sentencePacks: List<String>? = null,
    val snoozes: List<Snooze> = emptyList(),
) {
    @Serializable data class App(
        val pkg: String, val label: String, val rule: String, val freeN: Int, val method: String, val meditationSec: Int,
        val passMinutes: Int?, val reentrySec: Int, val enabled: Boolean, val addedAt: Long, val notifyFree: Boolean,
        val escalate: Boolean, val windowMode: String, val sourceMine: Boolean, val sourceDefault: Boolean,
        /** 이 값이 없던 때의 백업도 읽을 수 있게 기본값을 둬요. */
        val sourceEnglish: Boolean = false,
        val packsOff: String? = null,
        val timeMin: Int = TimeLimit.DEFAULT_MIN,
    )
    @Serializable data class Attempt(
        val id: String, val pkg: String, val startedAt: Long, val dayKey: String, val outcome: String,
        val method: String?, val durationMs: Long?, val emergencyReason: String?,
        val reasonNote: String? = null, val passMinutes: Int? = null,
    )
    @Serializable data class Snooze(
        val id: String, val startedAt: Long, val dayKey: String, val option: String, val until: Long,
        val endedAt: Long? = null, val reason: String? = null, val reasonNote: String? = null,
    )
    @Serializable data class Window(val pkg: String, val days: Int, val startMin: Int, val endMin: Int)
    @Serializable data class Sentence(val id: String, val text: String, val pkgs: String?, val enabled: Boolean, val createdAt: Long)

    /** 백업 제안 화면에 보여줄 요약 */
    val dayCount: Int get() = attempts.map { it.dayKey }.distinct().size

    companion object {
        const val VERSION = 1
    }
}

object BackupCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(file: BackupFile): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(json.encodeToString(BackupFile.serializer(), file).toByteArray()) }
        return out.toByteArray()
    }

    /** 사람이 열어 볼 수 있는 JSON 글자 */
    fun toJson(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    fun decode(bytes: ByteArray): BackupFile {
        val text = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }.decodeToString()
        val file = json.decodeFromString(BackupFile.serializer(), text)
        require(file.version <= BackupFile.VERSION) { "newer backup" }
        return file
    }

    fun fromEntities(
        apps: List<RestrictedAppEntity>, attempts: List<AttemptEntity>, windows: List<TimeWindowEntity>,
        sentences: List<SentenceEntity>, settings: Settings, now: Long, snoozes: List<SnoozeEntity> = emptyList(),
    ) = BackupFile(
        createdAt = now,
        apps = apps.map { BackupFile.App(it.pkg, it.label, it.rule, it.freeN, it.method, it.meditationSec, it.passMinutes, it.reentrySec,
            it.enabled, it.addedAt, it.notifyFree, it.escalate, it.windowMode, it.sourceMine, it.sourceDefault, it.sourceEnglish, it.packsOff, it.timeMin) },
        // 끝나지 않은 시도(PENDING)는 담지 않아요.
        attempts = attempts.filter { it.outcome != "PENDING" }.map {
            BackupFile.Attempt(it.id, it.pkg, it.startedAt, it.dayKey, it.outcome, it.method, it.durationMs, it.emergencyReason, it.reasonNote, it.passMinutes)
        },
        windows = windows.map { BackupFile.Window(it.pkg, it.days, it.startMin, it.endMin) },
        sentences = sentences.map { BackupFile.Sentence(it.id, it.text, it.pkgs, it.enabled, it.createdAt) },
        dayStartMin = settings.dayStartMin,
        emergencyPerDay = settings.emergencyPerDay,
        strictMode = settings.strictMode,
        sentencePacks = settings.sentencePacks?.sorted(),
        snoozes = snoozes.map { BackupFile.Snooze(it.id, it.startedAt, it.dayKey, it.option, it.until, it.endedAt, it.reason, it.reasonNote) },
    )

    /** 지금 기기의 내용을 백업 파일로 */
    suspend fun export(db: MumchitDatabase, store: SettingsStore): BackupFile = fromEntities(
        db.restrictedApps().observeAll().first(), db.attempts().all(), db.timeWindows().observeAll().first(),
        db.sentences().observeAll().first(), store.settings.first(), System.currentTimeMillis(), db.snoozes().all(),
    )

    /** 이 기기의 기록을 백업 내용으로 바꿔요. 한 트랜잭션이라 중간에 실패하면 그대로예요. */
    suspend fun restore(db: MumchitDatabase, store: SettingsStore, file: BackupFile) {
        db.withTransaction {
            db.attempts().deleteAll()
            db.snoozes().deleteAll()
            db.timeWindows().deleteAll()
            db.sentences().deleteAll()
            db.restrictedApps().deleteAll()
            file.apps.forEach { a ->
                db.restrictedApps().upsert(RestrictedAppEntity(a.pkg, a.label, a.rule, a.freeN, a.method, a.meditationSec, a.passMinutes,
                    a.reentrySec, a.enabled, a.addedAt, a.notifyFree, a.escalate, a.windowMode, a.sourceMine, a.sourceDefault, a.sourceEnglish, a.packsOff, a.timeMin))
            }
            file.attempts.forEach { t ->
                db.attempts().insert(AttemptEntity(t.id, t.pkg, t.startedAt, t.dayKey, t.outcome, t.method, t.durationMs, t.emergencyReason,
                    reasonNote = t.reasonNote, passMinutes = t.passMinutes))
            }
            file.snoozes.forEach { z -> db.snoozes().insert(SnoozeEntity(z.id, z.startedAt, z.dayKey, z.option, z.until, z.endedAt, z.reason, z.reasonNote)) }
            file.windows.forEach { w -> db.timeWindows().upsert(TimeWindowEntity(pkg = w.pkg, days = w.days, startMin = w.startMin, endMin = w.endMin)) }
            file.sentences.forEach { s -> db.sentences().upsert(SentenceEntity(s.id, s.text, s.pkgs, s.enabled, s.createdAt)) }
        }
        store.setDayStart(file.dayStartMin)
        store.setEmergencyPerDay(file.emergencyPerDay)
        store.setStrictMode(file.strictMode)
        store.setSentencePacks(file.sentencePacks?.toSet())
    }
}
