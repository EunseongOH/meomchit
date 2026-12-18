package app.mumchit.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [RestrictedAppEntity::class, AttemptEntity::class], version = 1, exportSchema = false)
abstract class MumchitDatabase : RoomDatabase() {
    abstract fun restrictedApps(): RestrictedAppDao
    abstract fun attempts(): AttemptDao

    companion object {
        @Volatile private var instance: MumchitDatabase? = null

        fun get(context: Context): MumchitDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, MumchitDatabase::class.java, "mumchit.db")
                    .build().also { instance = it }
            }
    }
}
