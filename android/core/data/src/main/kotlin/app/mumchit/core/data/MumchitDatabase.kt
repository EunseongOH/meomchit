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

/**
 * 4 → 5: 앱마다 뺀 문장 모음.
 * 예전에 어떤 앱에서만 끈 문장 출처가 있으면 그 앱에서 뺀 것으로 옮겨요. 모든 앱에서 껐던 것은 문장 탭에서 꺼진 것으로 봐요(SentencePackId.enabled).
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN packsOff TEXT")
        db.execSQL("UPDATE restricted_app SET packsOff = 'basic,korean,world' WHERE sourceDefault = 0 AND EXISTS (SELECT 1 FROM restricted_app WHERE sourceDefault = 1)")
        db.execSQL("UPDATE restricted_app SET packsOff = CASE WHEN packsOff IS NULL THEN 'english' ELSE packsOff || ',english' END WHERE sourceEnglish = 0 AND EXISTS (SELECT 1 FROM restricted_app WHERE sourceEnglish = 1)")
    }
}

/** 5 → 6: 정한 시간이 지나면 멈칫하는 규칙과 앱별 하루 사용 시간 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE restricted_app ADD COLUMN timeMin INTEGER NOT NULL DEFAULT 30")
        db.execSQL("CREATE TABLE IF NOT EXISTS usage_day (pkg TEXT NOT NULL, dayKey TEXT NOT NULL, ms INTEGER NOT NULL, PRIMARY KEY(pkg, dayKey))")
    }
}

/** 6 → 7: 직접 쓴 이유, 쓰기로 한 시간, 잠시 쉬기 기록 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE attempt ADD COLUMN reasonNote TEXT")
        db.execSQL("ALTER TABLE attempt ADD COLUMN passMinutes INTEGER")
        db.execSQL("CREATE TABLE IF NOT EXISTS snooze (id TEXT PRIMARY KEY NOT NULL, startedAt INTEGER NOT NULL, dayKey TEXT NOT NULL, option TEXT NOT NULL, until INTEGER NOT NULL, endedAt INTEGER, reason TEXT, reasonNote TEXT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_snooze_dayKey ON snooze (dayKey)")
    }
}

/** 7 → 8: 나간 뒤 같은 앱을 다시 열었는지 빨리 찾기 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_attempt_pkg_startedAt ON attempt (pkg, startedAt)")
    }
}

@Database(
    entities = [RestrictedAppEntity::class, AttemptEntity::class, TimeWindowEntity::class, SentenceEntity::class, UsageDayEntity::class, SnoozeEntity::class],
    version = 8,
    exportSchema = false,
)
abstract class MumchitDatabase : RoomDatabase() {
    abstract fun restrictedApps(): RestrictedAppDao
    abstract fun attempts(): AttemptDao
    abstract fun timeWindows(): TimeWindowDao
    abstract fun sentences(): SentenceDao
    abstract fun snoozes(): SnoozeDao
    abstract fun usage(): UsageDao

    companion object {
        @Volatile private var instance: MumchitDatabase? = null

        fun get(context: Context): MumchitDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, MumchitDatabase::class.java, "mumchit.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    .build().also { instance = it }
            }
    }
}
