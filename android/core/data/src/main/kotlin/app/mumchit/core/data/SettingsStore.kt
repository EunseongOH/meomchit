package app.mumchit.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class Settings(
    /** 하루 시작 시간(분). 기본 오전 4시 */
    val dayStartMin: Int = 240,
    val zoneId: String = java.util.TimeZone.getDefault().id,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private val dayStartKey = intPreferencesKey("day_start_min")

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(dayStartMin = p[dayStartKey] ?: Settings().dayStartMin)
    }

    suspend fun setDayStart(minutes: Int) {
        context.dataStore.edit { it[dayStartKey] = minutes }
    }
}
