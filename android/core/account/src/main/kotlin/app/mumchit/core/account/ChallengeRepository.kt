package app.mumchit.core.account

import android.content.Context
import app.mumchit.core.data.MumchitDatabase
import app.mumchit.core.data.Outcomes
import app.mumchit.core.data.RestrictedAppEntity
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.model.DayRule
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.first
import kotlin.time.Clock
import kotlinx.datetime.DatePeriod
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** 도전 한 명. days는 날짜 키(yyyy-mm-dd)별 연 횟수예요. */
data class Member(
    val userId: String,
    val nickname: String,
    val app: String?,
    val appLabel: String?,
    val goal: Int?,
    val accept: String,
    val forfeited: Boolean,
    val rank: Int?,
    val firstDay: LocalDate?,
    val days: Map<String, Int>,
    /** 들어온 길: maker(만든 사람), invite(목록 초대), link(링크) */
    val via: String = "invite",
) {
    val total: Int get() = days.values.sum()
}

data class UnlockRequest(
    val id: String,
    /** 같은 앱을 줄이는 도전 모두에 한 번에 보낸 요청은 askId가 같아요. */
    val askId: String, val challengeId: String, val requester: String, val app: String, val kind: String, val duration: String,
    val reason: String?, val status: String, val grantUntil: Instant?, val expiresAt: Instant, val votes: Map<String, Boolean>,
)

data class Challenge(
    val id: String,
    val kind: String,
    val creatorId: String,
    val days: Int,
    val criterion: String,
    val bet: String?,
    val status: String,
    val viaLink: Boolean,
    val startsAt: Instant?,
    val endsAt: Instant?,
    val createdAt: Instant,
    val members: List<Member>,
    /** 먼저 만들고 시작 전까지 사람을 모으는 도전. 예전 앱이 만든 도전은 false예요. */
    val room: Boolean = false,
    /** 모두에게 똑같이 적용되는 하루. 예전에 시작한 도전은 null이고, 그때는 각자의 설정을 따라요. */
    val dayRule: DayRule? = null,
) {
    val creator: Member? get() = members.firstOrNull { it.userId == creatorId }
    val joined: List<Member> get() = members.filter { it.accept == "accepted" }
    val waitingFor: List<Member> get() = members.filter { it.accept == "pending" }

    /** 만든 사람이 아직 사람을 모으는 중 */
    val gathering: Boolean get() = room && status == "sent"

    fun me(myId: String) = members.firstOrNull { it.userId == myId }
    fun others(myId: String) = members.filter { it.userId != myId && it.accept != "declined" }
}

/**
 * 도전 읽기와 쓰기. 받은 도전과 진행 중 도전을 서버에서 읽고, 내 도전 앱 목록을 기기에 저장해서
 * 엔진이 오프라인에서도 쓰게 해요. 개발 스펙 8.2, 9.2.
 */
class ChallengeRepository private constructor(private val context: Context) {
    private val account = AccountRepository.get(context)
    private val db = MumchitDatabase.get(context)
    private val store = SettingsStore(context)

    @Serializable private data class ChallengeRow(
        val id: String, val kind: String, val creator: String, val days: Int, val criterion: String, val bet: String? = null,
        val status: String, @SerialName("via_link") val viaLink: Boolean = false,
        @SerialName("starts_at") val startsAt: String? = null, @SerialName("ends_at") val endsAt: String? = null,
        @SerialName("created_at") val createdAt: String, val room: Boolean = false,
        @SerialName("day_start_min") val dayStartMin: Int? = null, val tz: String? = null,
    )
    @Serializable private data class MemberRow(
        @SerialName("challenge_id") val challengeId: String, @SerialName("user_id") val userId: String,
        @SerialName("app_package") val app: String? = null, @SerialName("app_label") val appLabel: String? = null,
        @SerialName("daily_goal") val goal: Int? = null, val accept: String,
        @SerialName("forfeited_at") val forfeitedAt: String? = null, val rank: Int? = null,
        @SerialName("first_day") val firstDay: String? = null, val via: String = "invite",
    )
    @Serializable private data class DayRow(
        @SerialName("challenge_id") val challengeId: String, @SerialName("user_id") val userId: String,
        @SerialName("day_key") val dayKey: String, val opens: Int,
    )
    @Serializable private data class ProfileRow(val id: String, val nickname: String? = null)
    @Serializable private data class UnlockRow(
        val id: String, @SerialName("ask_id") val askId: String, @SerialName("challenge_id") val challengeId: String, val requester: String,
        @SerialName("app_package") val app: String, val kind: String, val duration: String, val reason: String? = null,
        val status: String, @SerialName("grant_until") val grantUntil: String? = null, @SerialName("expires_at") val expiresAt: String,
    )
    @Serializable private data class VoteRow(@SerialName("request_id") val requestId: String, val voter: String, val approve: Boolean)

    /** 최근 허락 요청(내 도전들). 허락받은 해제를 기기에 맞춰요. */
    suspend fun unlockRequests(): List<UnlockRequest> {
        val sb = account.requireSupabase()
        val rows = sb.from("unlock_requests").select().decodeList<UnlockRow>()
        val votes = if (rows.isEmpty()) emptyList() else
            sb.from("unlock_votes").select { filter { isIn("request_id", rows.map { it.id }) } }.decodeList<VoteRow>()
        val list = rows.map { r ->
            UnlockRequest(r.id, r.askId, r.challengeId, r.requester, r.app, r.kind, r.duration, r.reason, r.status,
                r.grantUntil?.let(Instant::parse), Instant.parse(r.expiresAt),
                votes.filter { it.requestId == r.id }.associate { it.voter to it.approve })
        }
        val me = myId()
        val now = Clock.System.now()
        // 같은 앱을 여러 도전에서 줄이면 모두 동의한 뒤에야 grantUntil이 생겨요. 그 전에는 풀지 않아요.
        store.setUnlockGrants(list.filter { it.requester == me && it.status == "approved" && (it.grantUntil ?: now) > now }
            .associate { it.app to it.grantUntil!!.toEpochMilliseconds() })
        return list
    }

    /** 서버가 이 앱을 줄이는 내 진행 중 도전 모두에 요청을 보내요. */
    suspend fun requestUnlock(challengeId: String, app: String, duration: String, reason: String?) {
        account.invoke("unlock-request", buildJsonObject {
            put("challenge_id", challengeId); put("app", app); put("kind", "unlock"); put("duration", duration)
            reason?.let { put("reason", it) }
        })
    }

    suspend fun vote(requestId: String, approve: Boolean) {
        account.invoke("unlock-vote", buildJsonObject { put("request_id", requestId); put("approve", approve) })
    }

    suspend fun cancelUnlock(requestId: String) {
        account.invoke("unlock-cancel", buildJsonObject { put("request_id", requestId) })
    }

    fun myId(): String? = account.userId()

    /** 최근 도전(끝난 것 포함 30일) */
    suspend fun list(): List<Challenge> {
        runCatching { account.syncSettings() }
        val sb = account.requireSupabase()
        val rows = sb.from("challenges").select().decodeList<ChallengeRow>()
        if (rows.isEmpty()) {
            syncLocal(emptyList())
            return emptyList()
        }
        val ids = rows.map { it.id }
        val members = sb.from("challenge_members").select { filter { isIn("challenge_id", ids) } }.decodeList<MemberRow>()
        val days = sb.from("challenge_days").select { filter { isIn("challenge_id", ids) } }.decodeList<DayRow>()
        val names = sb.from("public_profiles").select { filter { isIn("id", members.map { it.userId }.distinct()) } }
            .decodeList<ProfileRow>().associate { it.id to it.nickname }
        val unknown = context.getString(R.string.unknown_user)
        val result = rows.map { c ->
            Challenge(
                id = c.id, kind = c.kind, creatorId = c.creator, days = c.days, criterion = c.criterion, bet = c.bet?.let { Presets.BET.decode(context, it) },
                status = c.status, viaLink = c.viaLink,
                startsAt = c.startsAt?.let(Instant::parse), endsAt = c.endsAt?.let(Instant::parse), createdAt = Instant.parse(c.createdAt),
                members = members.filter { it.challengeId == c.id }.map { m ->
                    Member(
                        userId = m.userId, nickname = names[m.userId] ?: unknown, app = m.app, appLabel = m.appLabel, goal = m.goal,
                        accept = m.accept, forfeited = m.forfeitedAt != null, rank = m.rank,
                        firstDay = m.firstDay?.let(LocalDate::parse),
                        days = days.filter { it.challengeId == c.id && it.userId == m.userId }.associate { it.dayKey to it.opens },
                        via = m.via,
                    )
                },
                room = c.room,
                // 이 휴대폰이 모르는 시간대면 도전 목록까지 막히지 않게 내 설정을 따라요.
                dayRule = c.dayStartMin?.let { min -> c.tz?.let { tz -> runCatching { DayRule(TimeZone.of(tz), min) }.getOrNull() } },
            )
        }.sortedByDescending { it.createdAt }
        syncLocal(result)
        runCatching { syncCheers(result, names) }
        return result
    }

    @kotlinx.serialization.Serializable
    private data class CheerRow(
        val id: String,
        @kotlinx.serialization.SerialName("from_user") val fromUser: String,
        val text: String,
        @kotlinx.serialization.SerialName("created_at") val createdAt: String,
    )

    /**
     * 도전 중일 때 친구가 보낸 응원을 기기에 받아 둬요. 멈칫 화면의 문장으로 쓰여요(기능 명세 6.3).
     * 도전이 없으면 비워요. 멈칫 화면에서 누른 신고도 여기서 보내요(엔진은 서버를 부르지 않아요).
     */
    private suspend fun syncCheers(list: List<Challenge>, names: Map<String, String?>) {
        val me = myId() ?: return
        val live = list.filter { it.status == "active" }
        val partners = live.flatMap { c -> c.others(me).map { it.userId } }.toSet()
        if (partners.isEmpty()) {
            store.setCheers(emptyList())
        } else {
            val since = (Clock.System.now() - kotlin.time.Duration.parse("7d")).toString()
            val rows = account.requireSupabase().from("cheers").select {
                filter { eq("to_user", me); gte("created_at", since) }
            }.decodeList<CheerRow>()
            store.setCheers(rows.filter { it.fromUser in partners }.mapNotNull { r ->
                Presets.CHEER.decode(context, r.text)?.let {
                    app.mumchit.core.data.CheerCache(r.id, r.fromUser, names[r.fromUser] ?: context.getString(R.string.unknown_user), it)
                }
            })
        }
        val reports = store.pendingCheerReports()
        if (reports.isNotEmpty()) {
            val sent = mutableSetOf<String>()
            reports.forEach { line ->
                val (cheerId, fromId) = line.split('|').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
                runCatching {
                    account.invoke("report", buildJsonObject { put("target_user", fromId); put("reason", "offensive"); put("cheer_id", cheerId) })
                }.onSuccess { sent += line }
            }
            store.doneCheerReports(sent)
        }
    }

    /**
     * 내 도전 앱을 기기에 맞춰요: 엔진이 쓰는 도전 앱 목록, 제한 목록에 없으면 더하기(9.2의 4번).
     * 도전으로 더해진 앱은 무료 한도에 세지 않아요(기능 명세 8장).
     */
    private suspend fun syncLocal(list: List<Challenge>) {
        val me = myId() ?: return
        val mine = list.filter { it.status == "waiting" || it.status == "active" }
            .mapNotNull { c -> c.me(me)?.takeIf { it.accept == "accepted" && !it.forfeited } }
        store.setChallengeApps(mine.mapNotNull { it.app }.toSet())
        val restricted = db.restrictedApps().observeAll().first().associateBy { it.pkg }
        mine.forEach { m ->
            val pkg = m.app ?: return@forEach
            val existing = restricted[pkg]
            if (existing == null) {
                db.restrictedApps().upsert(RestrictedAppEntity(pkg = pkg, label = m.appLabel ?: pkg, freeN = DEFAULT_FREE_FOR_CHALLENGE,
                    windowMode = RestrictedAppEntity.WINDOW_ALWAYS))
            } else if (!existing.enabled) {
                db.restrictedApps().upsert(existing.copy(enabled = true))
            }
        }
    }

    /** 도전 전 14일 하루 평균(가장 많이 줄인 사람 기준). 기록이 없으면 null */
    suspend fun baseline(pkg: String): Double? {
        val today = today()
        val from = today.minus(DatePeriod(days = 14))
        val to = today.minus(DatePeriod(days = 1))
        val first = db.attempts().firstDay(pkg)?.let(LocalDate::parse) ?: return null
        if (first > from) return null
        val opened = db.attempts().forApp(pkg, from.toString(), to.toString()).count { it.outcome in Outcomes.OPENED }
        return opened / 14.0
    }

    /** 도전을 먼저 만들어요. 사람은 invite()나 링크(SocialRepository.createInvite)로 모아요. */
    suspend fun open(app: String, label: String, days: Int, criterion: String, goal: Int?, bet: String?, dayStartMin: Int): String {
        // 도전의 하루는 서버에 있는 내 시간대로 나눠서, 먼저 맞춰요.
        account.syncSettings()
        val res = account.invoke("challenge-create", buildJsonObject {
            put("room", true); put("day_start_min", dayStartMin)
            put("days", days); put("criterion", criterion); put("app", app); put("app_label", label)
            goal?.let { put("goal", it) }
            bet?.let { put("bet", Presets.BET.encode(context, it)) }
            baseline(app)?.let { put("baseline", it) }
        })
        return res["challenge_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    /** 연결된 사람 초대. 여럿이 도전을 만들 수 없으면 두 번째부터 ApiException(FEATURE_LOCKED) */
    suspend fun invite(id: String, userId: String) {
        account.invoke("challenge-invite", buildJsonObject { put("challenge_id", id); put("user_id", userId) })
    }

    /** 시작 전에 참여자를 빼거나, 답하지 않은 초대를 거둬요. */
    suspend fun removeMember(id: String, userId: String) {
        account.invoke("challenge-remove", buildJsonObject { put("challenge_id", id); put("user_id", userId) })
    }

    /** 차단한 사람이 있으면 ApiException(BLOCKED_MEMBER). 확인했으면 okBlocked로 다시 불러요. */
    suspend fun respond(id: String, accept: Boolean, app: String?, label: String?, goal: Int?, okBlocked: Boolean = false) {
        account.invoke("challenge-respond", buildJsonObject {
            put("challenge_id", id); put("accept", accept); if (okBlocked) put("ok_blocked", true)
            if (app != null) { put("app", app); put("app_label", label ?: app); baseline(app)?.let { put("baseline", it) } }
            goal?.let { put("goal", it) }
        })
    }

    /** 만든 사람이 지금 모인 사람끼리 시작(나 포함 2명부터) */
    suspend fun start(id: String) { account.invoke("challenge-start", buildJsonObject { put("challenge_id", id) }) }

    suspend fun cancel(id: String) { account.invoke("challenge-cancel", buildJsonObject { put("challenge_id", id) }) }
    suspend fun forfeit(id: String) { account.invoke("challenge-forfeit", buildJsonObject { put("challenge_id", id) }) }

    /**
     * 도전 앱의 하루 연 횟수 올리기(8.2). 오늘과 지난 날을 모두 다시 올려서 늦게 온 값도 맞춰요.
     * 같은 날은 서버가 가장 큰 값을 남겨요. 기록을 초기화해도 올린 횟수는 줄지 않아요.
     */
    suspend fun uploadDayCounts() {
        val me = myId() ?: return
        val device = account.deviceId()
        val myRule = myDayRule()
        // 허락받은 해제도 같이 맞춰요(푸시를 못 받은 경우).
        runCatching { unlockRequests() }
        list().filter { it.status == "active" }.forEach { c ->
            val m = c.me(me) ?: return@forEach
            val app = m.app ?: return@forEach
            val first = m.firstDay ?: return@forEach
            // 횟수는 도전의 하루로 다시 나눠요. 기록에 적힌 날짜는 내 설정을 따른 거라 쓰지 않아요.
            val rule = c.dayRule ?: myRule
            val last = minOf(rule.dayOf(Clock.System.now()), first.plus(DatePeriod(days = c.days - 1)))
            if (last < first) return@forEach
            // 시간대까지 다르면 두 날짜가 이틀까지 어긋날 수 있어서 앞뒤로 넉넉히 읽어요.
            val around = DatePeriod(days = 2)
            val opened = db.attempts().forApp(app, first.minus(around).toString(), last.plus(around).toString())
                .filter { it.outcome in Outcomes.OPENED }.map { Instant.fromEpochMilliseconds(it.startedAt) }
            DayCounts.toUpload(first, last, rule.dayOf(installedAt()), DayCounts.byDay(opened, rule)).forEach { (day, n) ->
                runCatching {
                    account.invoke("day-count", buildJsonObject {
                        put("challenge_id", c.id); put("day_key", day.toString()); put("opens", n); put("device_id", device)
                    })
                }
            }
        }
    }

    private suspend fun today(): LocalDate = myDayRule().dayOf(Clock.System.now())

    /** 이 휴대폰에 멈칫을 설치한 시각 */
    private fun installedAt(): Instant =
        Instant.fromEpochMilliseconds(context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime)

    /** 홈과 기록에 쓰는 내 하루 */
    private suspend fun myDayRule(): DayRule = store.settings.first().let { DayRule(TimeZone.of(it.zoneId), it.dayStartMin) }

    companion object {
        /** 도전을 받으며 새로 제한하는 앱은 하루 10번까지 그냥 열려요(화면 디자인의 받은 도전). */
        const val DEFAULT_FREE_FOR_CHALLENGE = 10

        @Volatile private var instance: ChallengeRepository? = null
        fun get(context: Context): ChallengeRepository =
            instance ?: synchronized(this) { instance ?: ChallengeRepository(context.applicationContext).also { instance = it } }
    }
}
