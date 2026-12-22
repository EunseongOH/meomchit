package app.mumchit.core.data

import android.content.Context
import app.mumchit.core.model.entitlement.Entitlements
import app.mumchit.core.model.entitlement.Gate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 기능 권한(개발 스펙 8.7). 서버에서 마지막으로 받은 값을 파일에 두어 오프라인에서도 써요.
 * 받은 적이 없으면 앱에 넣어 둔 기본값을 써요.
 */
class EntitlementRepository private constructor(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val cacheFile = File(context.filesDir, "entitlements.json")

    /** 앱에 넣어 둔 기본값(로그인 전, 구매 전) */
    val bundled: Entitlements =
        context.assets.open("entitlements_default.json").bufferedReader().use { json.decodeFromString(it.readText()) }

    private val _current = MutableStateFlow(
        runCatching { json.decodeFromString(Entitlements.serializer(), cacheFile.readText()) }.getOrNull() ?: bundled,
    )
    val current: StateFlow<Entitlements> = _current

    fun gate(): Gate = Gate(_current.value)

    /** 무료 기본값의 Gate. 멈칫 플러스 안내에 "무료는 N개까지"를 보여줄 때 써요. */
    fun bundledGate(): Gate = Gate(bundled)

    /** 서버에서 받은 값으로 바꿔요. */
    fun update(e: Entitlements) {
        _current.value = e
        runCatching { cacheFile.writeText(json.encodeToString(Entitlements.serializer(), e)) }
    }

    /** 로그아웃하고 구매도 없을 때 기본값으로 돌아가요. */
    fun reset() {
        _current.value = bundled
        cacheFile.delete()
    }

    companion object {
        @Volatile private var instance: EntitlementRepository? = null
        fun get(context: Context): EntitlementRepository =
            instance ?: synchronized(this) {
                instance ?: EntitlementRepository(context.applicationContext).also { instance = it }
            }
    }
}
