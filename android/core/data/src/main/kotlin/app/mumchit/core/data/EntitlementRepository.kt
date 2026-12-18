package app.mumchit.core.data

import android.content.Context
import app.mumchit.core.model.entitlement.Entitlements
import app.mumchit.core.model.entitlement.Gate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

/**
 * 기능 권한(개발 스펙 8.7). 서버에서 받기 전까지는 앱에 넣어 둔 기본값을 써요.
 * 서버 연결(my_entitlements)은 계정 단계에서 붙여요.
 */
class EntitlementRepository private constructor(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private val bundled: Entitlements =
        context.assets.open("entitlements_default.json").bufferedReader().use { json.decodeFromString(it.readText()) }

    private val _current = MutableStateFlow(bundled)
    val current: StateFlow<Entitlements> = _current

    fun gate(): Gate = Gate(_current.value)

    companion object {
        @Volatile private var instance: EntitlementRepository? = null
        fun get(context: Context): EntitlementRepository =
            instance ?: synchronized(this) {
                instance ?: EntitlementRepository(context.applicationContext).also { instance = it }
            }
    }
}
