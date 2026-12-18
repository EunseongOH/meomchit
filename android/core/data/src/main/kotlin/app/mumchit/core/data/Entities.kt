package app.mumchit.core.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 제한한 앱과 그 앱의 규칙. 개발 스펙 5.1 restricted_app. */
@Entity(tableName = "restricted_app")
data class RestrictedAppEntity(
    @PrimaryKey val pkg: String,
    val label: String,
    /** EVERY = 열 때마다, N_FREE = N번까지 그냥 열기 */
    val rule: String = RULE_N_FREE,
    val freeN: Int = 3,
    /** TYPING, MEDITATION, BOTH(번갈아) */
    val method: String = METHOD_TYPING,
    val meditationSec: Int = 60,
    /** null = 매번 물어보기 */
    val passMinutes: Int? = null,
    val reentrySec: Int = 60,
    val enabled: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val RULE_EVERY = "EVERY"
        const val RULE_N_FREE = "N_FREE"
        const val METHOD_TYPING = "TYPING"
        const val METHOD_MEDITATION = "MEDITATION"
        const val METHOD_BOTH = "BOTH"
    }
}

/** 실행 시도 하나. outcome 이름은 engine의 Outcome과 같아요. */
@Entity(tableName = "attempt", indices = [Index("dayKey", "pkg")])
data class AttemptEntity(
    @PrimaryKey val id: String,
    val pkg: String,
    val startedAt: Long,
    /** yyyy-MM-dd, dayKey()로만 계산해요 */
    val dayKey: String,
    val outcome: String,
    val method: String? = null,
    val durationMs: Long? = null,
    /** 급한 일로 열 때 고른 이유(선택). 기록에만 남아요 */
    val emergencyReason: String? = null,
    val synced: Boolean = false,
)
