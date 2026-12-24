package app.mumchit.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 1 → 2: 시도에 급한 일 이유 열 추가 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE attempt ADD COLUMN emergencyReason TEXT")
    }
}

/** 2 → 3: 앱 옵션 열, 시간대, 내 문장 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN notifyFree INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN escalate INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN windowMode TEXT NOT NULL DEFAULT 'ALWAYS'")
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN sourceMine INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN sourceDefault INTEGER NOT NULL DEFAULT 1")
        db.execSQL("CREATE TABLE IF NOT EXISTS time_window (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, pkg TEXT NOT NULL, days INTEGER NOT NULL, startMin INTEGER NOT NULL, endMin INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_time_window_pkg ON time_window (pkg)")
        db.execSQL("CREATE TABLE IF NOT EXISTS sentence (id TEXT PRIMARY KEY NOT NULL, text TEXT NOT NULL, pkgs TEXT, enabled INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
    }
}

/** 3 → 4: 문장 출처에 영어 문장 모음. 처음에는 꺼져 있어요 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN sourceEnglish INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(
    entities = [RestrictedAppEntity::class, AttemptEntity::class, TimeWindowEntity::class, SentenceEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class MumchitDatabase : RoomDatabase() {
    abstract fun restrictedApps(): RestrictedAppDao
    abstract fun attempts(): AttemptDao
    abstract fun timeWindows(): TimeWindowDao
    abstract fun sentences(): SentenceDao

    companion object {
        @Volatile private var instance: MumchitDatabase? = null

        fun get(context: Context): MumchitDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, MumchitDatabase::class.java, "mumchit.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build().also { instance = it }
            }
    }
}
