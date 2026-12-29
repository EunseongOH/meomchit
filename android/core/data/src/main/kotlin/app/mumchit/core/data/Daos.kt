package app.mumchit.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RestrictedAppDao {
    @Query("SELECT * FROM restricted_app ORDER BY addedAt")
    fun observeAll(): Flow<List<RestrictedAppEntity>>

    @Upsert
    suspend fun upsert(app: RestrictedAppEntity)

    @Query("DELETE FROM restricted_app WHERE pkg = :pkg")
    suspend fun delete(pkg: String)

    @Query("DELETE FROM restricted_app")
    suspend fun deleteAll()

    @Query("SELECT * FROM restricted_app WHERE pkg = :pkg")
    fun observe(pkg: String): Flow<RestrictedAppEntity?>
}

@Dao
interface TimeWindowDao {
    @Query("SELECT * FROM time_window ORDER BY id")
    fun observeAll(): Flow<List<TimeWindowEntity>>

    @Query("SELECT * FROM time_window WHERE pkg = :pkg ORDER BY id")
    fun observeFor(pkg: String): Flow<List<TimeWindowEntity>>

    @Upsert
    suspend fun upsert(window: TimeWindowEntity)

    @Query("DELETE FROM time_window WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM time_window WHERE pkg = :pkg")
    suspend fun deleteFor(pkg: String)

    @Query("DELETE FROM time_window")
    suspend fun deleteAll()
}

@Dao
interface SentenceDao {
    @Query("SELECT * FROM sentence ORDER BY createdAt")
    fun observeAll(): Flow<List<SentenceEntity>>

    @Upsert
    suspend fun upsert(sentence: SentenceEntity)

    @Query("DELETE FROM sentence WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM sentence")
    suspend fun deleteAll()
}

@Dao
interface SnoozeDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(snooze: SnoozeEntity)

    /** 쉬는 중에 다시 켰어요. */
    @Query("UPDATE snooze SET endedAt = :now WHERE endedAt IS NULL AND until > :now")
    suspend fun endNow(now: Long)

    /** 날짜 키 범위(포함) */
    @Query("SELECT * FROM snooze WHERE dayKey BETWEEN :from AND :to ORDER BY startedAt DESC")
    fun observeRange(from: String, to: String): Flow<List<SnoozeEntity>>

    @Query("SELECT * FROM snooze ORDER BY startedAt")
    suspend fun all(): List<SnoozeEntity>

    @Query("DELETE FROM snooze")
    suspend fun deleteAll()
}

@Dao
interface UsageDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(usage: UsageDayEntity): Long

    @Query("UPDATE usage_day SET ms = ms + :ms WHERE pkg = :pkg AND dayKey = :dayKey")
    suspend fun increase(pkg: String, dayKey: String, ms: Long)

    @Transaction
    suspend fun add(pkg: String, dayKey: String, ms: Long) {
        if (insert(UsageDayEntity(pkg, dayKey, ms)) == -1L) increase(pkg, dayKey, ms)
    }

    @Query("SELECT * FROM usage_day WHERE dayKey = :dayKey")
    suspend fun forDay(dayKey: String): List<UsageDayEntity>

    @Query("SELECT * FROM usage_day WHERE dayKey = :dayKey")
    fun observeDay(dayKey: String): Flow<List<UsageDayEntity>>

    @Query("SELECT * FROM usage_day WHERE pkg = :pkg AND dayKey BETWEEN :from AND :to")
    fun observeFor(pkg: String, from: String, to: String): Flow<List<UsageDayEntity>>

    /** 기록 초기화(ResetDialog)에 써요. */
    @Query("DELETE FROM usage_day")
    suspend fun deleteAll()
}

data class PkgCount(val pkg: String, val outcome: String, val n: Int)

@Dao
interface AttemptDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(attempt: AttemptEntity)

    @Query("UPDATE attempt SET outcome = :outcome, durationMs = :durationMs WHERE id = :id")
    suspend fun finish(id: String, outcome: String, durationMs: Long?)

    /** 멈칫 화면이 떠 있는 채로 앱이 꺼지면 결과가 정해지지 않은 시도가 남아요. 나간 것으로 정리해요. */
    @Query("UPDATE attempt SET outcome = 'LEFT' WHERE outcome = 'PENDING'")
    suspend fun closePending()

    /** 나간 멈칫 화면이 곧바로 다시 떠서 같은 시도를 이어 가요. */
    @Query("UPDATE attempt SET outcome = 'PENDING', durationMs = NULL WHERE id = :id AND outcome = 'LEFT'")
    suspend fun reopen(id: String): Int

    /**
     * 나간 뒤 [awayMs] 동안 그 앱을 다시 열지 않은 시도를 참음으로 바꿔요. LEFT의 durationMs는 시작부터 나갈 때까지예요.
     * 앱이 꺼져서 언제 나갔는지 모르는 시도는 그대로 둬요. 바꾼 개수를 돌려줘요.
     */
    @Query("""UPDATE attempt SET outcome = 'STAYED_AWAY'
        WHERE outcome = 'LEFT' AND durationMs IS NOT NULL AND startedAt + durationMs + :awayMs <= :now
        AND NOT EXISTS (SELECT 1 FROM attempt AS later WHERE later.pkg = attempt.pkg AND later.startedAt > attempt.startedAt
            AND later.startedAt < attempt.startedAt + attempt.durationMs + :awayMs)""")
    suspend fun settleLeft(now: Long, awayMs: Long): Int

    @Query("SELECT * FROM attempt WHERE id = :id")
    suspend fun byId(id: String): AttemptEntity?

    /** 왜, 얼마나 쓰려고 열었는지 */
    @Query("UPDATE attempt SET emergencyReason = :reason, reasonNote = :note, passMinutes = :minutes WHERE id = :id")
    suspend fun setDetail(id: String, reason: String?, note: String?, minutes: Int?)

    @Query("SELECT pkg, outcome, COUNT(*) AS n FROM attempt WHERE dayKey = :dayKey GROUP BY pkg, outcome")
    suspend fun countsForDay(dayKey: String): List<PkgCount>

    @Query("SELECT * FROM attempt WHERE dayKey = :dayKey ORDER BY startedAt DESC")
    fun observeDay(dayKey: String): Flow<List<AttemptEntity>>

    /** 날짜 키 범위(포함). 기록 화면의 주간 묶음에 써요. */
    @Query("SELECT * FROM attempt WHERE dayKey BETWEEN :from AND :to ORDER BY startedAt DESC")
    fun observeRange(from: String, to: String): Flow<List<AttemptEntity>>

    @Query("SELECT COUNT(*) FROM attempt")
    suspend fun total(): Int

    @Query("SELECT * FROM attempt ORDER BY startedAt")
    suspend fun all(): List<AttemptEntity>

    /** 한 앱의 날짜 범위 시도(도전 횟수, 도전 전 평균) */
    @Query("SELECT * FROM attempt WHERE pkg = :pkg AND dayKey BETWEEN :from AND :to")
    suspend fun forApp(pkg: String, from: String, to: String): List<AttemptEntity>

    @Query("SELECT MIN(dayKey) FROM attempt WHERE pkg = :pkg")
    suspend fun firstDay(pkg: String): String?

    /** 기록 초기화(ResetDialog)와 백업 불러오기에 써요. */
    @Query("DELETE FROM attempt")
    suspend fun deleteAll()
}
