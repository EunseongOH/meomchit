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

@Database(entities = [RestrictedAppEntity::class, AttemptEntity::class], version = 2, exportSchema = false)
abstract class MumchitDatabase : RoomDatabase() {
    abstract fun restrictedApps(): RestrictedAppDao
    abstract fun attempts(): AttemptDao

    companion object {
        @Volatile private var instance: MumchitDatabase? = null

        fun get(context: Context): MumchitDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, MumchitDatabase::class.java, "mumchit.db")
                    .addMigrations(MIGRATION_1_2)
                    .build().also { instance = it }
            }
    }
}
