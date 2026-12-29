package app.mumchit.core.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 제한한 앱과 그 앱의 규칙. 개발 스펙 5.1 restricted_app. */
@Entity(tableName = "restricted_app")
data class RestrictedAppEntity(
    @PrimaryKey val pkg: String,
    val label: String,
    /** EVERY = 열 때마다, N_FREE = N번까지 그냥 열기, TIME = 하루에 [timeMin]분까지 그냥 쓰기 */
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
    /** 그냥 열 때 남은 횟수 알림 */
    val notifyFree: Boolean = true,
    /** 많이 열수록 조금씩 길게 */
    val escalate: Boolean = true,
    /** ALWAYS(하루 종일) 또는 WINDOWS(정한 시간에만) */
    val windowMode: String = WINDOW_ALWAYS,
    /** 예전에 앱마다 고르던 문장 출처. 지금은 문장 탭에서 한 번에 고르고, 여기 값은 옮겨 올 때만 읽어요(SentencePackId.enabled). */
    val sourceMine: Boolean = true,
    val sourceDefault: Boolean = true,
    val sourceEnglish: Boolean = false,
    /** 이 앱에서만 뺀 문장 모음의 key를 쉼표로 이어 적어요. null이면 켜둔 모음이 다 나와요. [packsOffSet]으로 읽어요. */
    val packsOff: String? = null,
    /** 하루에 그냥 쓸 시간(분). rule이 TIME일 때만 써요. */
    val timeMin: Int = TimeLimit.DEFAULT_MIN,
) {
    val packsOffSet: Set<SentencePackId> get() = packsOff.orEmpty().split(',').mapNotNull(SentencePackId::of).toSet()

    fun withPacksOff(off: Set<SentencePackId>) = copy(packsOff = off.sorted().joinToString(",") { it.key }.ifEmpty { null })

    companion object {
        const val RULE_EVERY = "EVERY"
        const val RULE_N_FREE = "N_FREE"
        const val RULE_TIME = "TIME"
        const val METHOD_TYPING = "TYPING"
        const val METHOD_MEDITATION = "MEDITATION"
        const val METHOD_BOTH = "BOTH"
        const val WINDOW_ALWAYS = "ALWAYS"
        const val WINDOW_WINDOWS = "WINDOWS"
    }
}

/** 실행 시도 하나. outcome 이름은 engine의 Outcome과 같아요. */
@Entity(tableName = "attempt", indices = [Index("dayKey", "pkg"), Index("pkg", "startedAt")])
data class AttemptEntity(
    @PrimaryKey val id: String,
    val pkg: String,
    val startedAt: Long,
    /** yyyy-MM-dd, dayKey()로만 계산해요 */
    val dayKey: String,
    val outcome: String,
    val method: String? = null,
    val durationMs: Long? = null,
    /** 그래도 열거나 급한 일로 열 때 고른 이유의 키(선택). 처음에는 급한 일에만 있어서 이름이 이래요. */
    val emergencyReason: String? = null,
    val synced: Boolean = false,
    /** 이유로 "기타"를 고르고 직접 쓴 글. 이용 기록(Track)에는 넣지 않아요. */
    val reasonNote: String? = null,
    /** 멈칫 화면을 지나 열 때 쓰기로 한 시간(분) */
    val passMinutes: Int? = null,
)

/** 잠시 쉬기 한 번. 얼마나 쉬기로 했고 왜 쉬었는지 기록에서 보여줘요. */
@Entity(tableName = "snooze", indices = [Index("dayKey")])
data class SnoozeEntity(
    @PrimaryKey val id: String,
    val startedAt: Long,
    /** yyyy-MM-dd, dayKey()로만 계산해요 */
    val dayKey: String,
    /** 고른 시간의 키(15m, 1h, today) */
    val option: String,
    /** 끝나기로 한 시각 */
    val until: Long,
    /** 끝나기 전에 다시 켠 시각 */
    val endedAt: Long? = null,
    val reason: String? = null,
    val reasonNote: String? = null,
)

/** 제한한 앱을 하루에 쓴 시간. 잠시 쉬기 중이나 시간대 밖에서 쓴 시간은 넣지 않아요. 서버와 백업에는 올리지 않아요. */
@Entity(tableName = "usage_day", primaryKeys = ["pkg", "dayKey"])
data class UsageDayEntity(val pkg: String, val dayKey: String, val ms: Long)

/** 앱별 적용 시간대. days 비트는 core.model.TimeWindow와 같아요. */
@Entity(tableName = "time_window", indices = [Index("pkg")])
data class TimeWindowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pkg: String,
    val days: Int,
    val startMin: Int,
    val endMin: Int,
) {
    fun toModel() = app.mumchit.core.model.TimeWindow(days, startMin, endMin)
}

/** 내 문장. pkgs가 null이면 모든 앱에서 나와요. 쉼표로 패키지 이름을 이어 붙여요. */
@Entity(tableName = "sentence")
data class SentenceEntity(
    @PrimaryKey val id: String,
    val text: String,
    val pkgs: String? = null,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun appliesTo(pkg: String) = pkgs == null || pkg in pkgs.split(',')
    val pkgList: List<String> get() = pkgs?.split(',')?.filter { it.isNotEmpty() }.orEmpty()
}
