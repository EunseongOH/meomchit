package app.mumchit.core.account

import android.content.Context
import app.mumchit.core.data.EntitlementRepository
import app.mumchit.core.data.Track
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Clock
import kotlin.time.Instant

/** 모아 둔 이용 기록을 서버로 보내요. 로그인하지 않아도 보내고, 로그인했어도 계정을 알 수 있는 값은 보내지 않아요. */
object EventUpload {
    /** 이용 기록을 담은 개인정보처리방침의 시행일. 그 전에 생긴 기록은 보내지 않아요. */
    private val SINCE = Instant.parse("2027-01-05T00:00:00+09:00")
    private const val BATCH = 200
    private val mutex = Mutex()

    /** 남은 것까지 다 보냈으면 true. 실패한 것은 휴대폰에 남아서 다음에 다시 보내요. */
    suspend fun send(context: Context): Boolean = mutex.withLock {
        if (!AccountConfig.serverReady) return true
        val repo = AccountRepository.get(context)
        runCatching {
            for (f in Track.forgets()) {
                repo.sendEvents(buildJsonObject { put("action", "forget"); put("install", f.install); put("pause_only", f.pauseOnly) })
                Track.forgotten(f)
            }
            if (Clock.System.now() < SINCE) return true
            val plus = EntitlementRepository.get(context).current.value.validUntil != null
            while (true) {
                val batch = Track.batch(BATCH, SINCE.toEpochMilliseconds()) ?: break
                val body = buildJsonObject {
                    put("install", batch.install)
                    put("os", android.os.Build.VERSION.SDK_INT)
                    put("signed_in", repo.isLoggedIn)
                    put("plus", plus)
                    putJsonArray("events") {
                        batch.events.forEach { e ->
                            add(buildJsonObject {
                                put("id", e.id); put("name", e.name); put("at", e.at); put("session", e.session)
                                put("app", e.app); put("lang", e.lang); put("props", Json.parseToJsonElement(e.props))
                            })
                        }
                    }
                }
                try {
                    repo.sendEvents(body)
                } catch (e: ApiException) {
                    if (e.status != 400) throw e // 400은 다시 보내도 받지 않으니 버리고 넘어가요
                }
                Track.sent(batch)
            }
        }.isSuccess
    }
}
