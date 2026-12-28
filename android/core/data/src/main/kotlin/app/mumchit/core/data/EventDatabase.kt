package app.mumchit.core.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** 서버로 보내기 전까지 모아 두는 이용 기록 */
@Entity(tableName = "event")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val id: String,
    val name: String,
    val at: Long,
    val session: String?,
    val app: String,
    val lang: String,
    /** JSON 객체 */
    val props: String,
)

/** Track이 자기 스레드에서만 불러서 suspend로 두지 않아요. */
@Dao
interface EventDao {
    @Insert fun insert(e: EventEntity)
    @Query("SELECT * FROM event ORDER BY seq LIMIT :limit") fun oldest(limit: Int): List<EventEntity>
    @Query("DELETE FROM event WHERE seq <= :seq") fun deleteUpTo(seq: Long)
    @Query("DELETE FROM event WHERE seq <= (SELECT MAX(seq) FROM event) - :keep") fun trim(keep: Int)
    @Query("DELETE FROM event WHERE at < :at") fun deleteBefore(at: Long)
    @Query("DELETE FROM event WHERE name IN (:names)") fun deleteNamed(names: List<String>)
    @Query("DELETE FROM event") fun clear()
}

/** 멈칫 기록(MumchitDatabase)과 따로 둬요. 백업에 들어가지 않고, 잃어버려도 괜찮은 데이터예요. */
@Database(entities = [EventEntity::class], version = 1, exportSchema = false)
abstract class EventDatabase : RoomDatabase() {
    abstract fun events(): EventDao

    companion object {
        fun open(context: Context): EventDatabase =
            Room.databaseBuilder(context, EventDatabase::class.java, "events.db").fallbackToDestructiveMigration(true).build()
    }
}
