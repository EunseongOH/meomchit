package app.mumchit.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
}

data class PkgCount(val pkg: String, val outcome: String, val n: Int)

@Dao
interface AttemptDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(attempt: AttemptEntity)

    @Query("UPDATE attempt SET outcome = :outcome, durationMs = :durationMs WHERE id = :id")
    suspend fun finish(id: String, outcome: String, durationMs: Long?)

    @Query("SELECT pkg, outcome, COUNT(*) AS n FROM attempt WHERE dayKey = :dayKey GROUP BY pkg, outcome")
    suspend fun countsForDay(dayKey: String): List<PkgCount>

    @Query("SELECT * FROM attempt WHERE dayKey = :dayKey ORDER BY startedAt DESC")
    fun observeDay(dayKey: String): Flow<List<AttemptEntity>>
}
