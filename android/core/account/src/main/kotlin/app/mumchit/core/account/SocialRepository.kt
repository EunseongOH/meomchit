package app.mumchit.core.account

import android.content.Context
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Instant

data class Friend(val id: String, val nickname: String)

data class InvitePreview(
    val kind: String, val inviterNickname: String?, val valid: Boolean, val challengeId: String?,
    val appLabel: String? = null, val appPackage: String? = null, val days: Int? = null, val criterion: String? = null, val bet: String? = null,
    /** open(참여할 수 있음), full(자리가 참), started(이미 시작함), closed(기간이 지났거나 취소됨) */
    val state: String = "open",
    /** 지금까지 모인 사람 수(만든 사람 포함) */
    val gathered: Int? = null,
    /** 도전에서 다음 하루가 시작되는 시각 */
    val dayStartAt: Instant? = null,
)

data class Invite(val code: String, val url: String)

/**
 * 친구 기능. 읽기는 Postgrest(RLS), 쓰기는 Edge Function이에요(개발 스펙 6장, 7장).
 * 서버가 안 돼도 멈칫 기능에는 영향이 없어요.
 */
class SocialRepository private constructor(private val context: Context, private val account: AccountRepository) {

    @Serializable private data class FriendshipRow(@SerialName("user_a") val a: String, @SerialName("user_b") val b: String)
    @Serializable private data class ProfileRow(val id: String, val nickname: String? = null)

    suspend fun friends(): List<Friend> {
        val me = account.userId() ?: return emptyList()
        val db = account.requireSupabase()
        val ids = db.from("friendships").select().decodeList<FriendshipRow>().map { if (it.a == me) it.b else it.a }
        if (ids.isEmpty()) return emptyList()
        // 차단했거나 탈퇴한 사람은 public_profiles에서 빠지거나 이름이 없어요.
        return db.from("public_profiles").select { filter { isIn("id", ids) } }.decodeList<ProfileRow>()
            .filter { it.nickname != null }
            .map { Friend(it.id, it.nickname!!) }
            .sortedBy { it.nickname }
    }

    suspend fun createInvite(challengeId: String? = null): Invite {
        val res = account.invoke("invite-create", buildJsonObject {
            put("kind", if (challengeId == null) "friend" else "challenge")
            challengeId?.let { put("challenge_id", it) }
        })
        return Invite(res.str("code").orEmpty(), res.str("url").orEmpty())
    }

    /** 초대 카드 이미지(JPEG)를 올리고 공개 주소를 받아요. 링크 미리보기가 이 이미지를 써요. */
    suspend fun uploadInviteCard(code: String, jpeg: ByteArray): String? {
        val res = account.invoke("invite-card", buildJsonObject {
            put("code", code)
            put("image_base64", android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP))
        })
        return res.str("url")
    }

    suspend fun preview(code: String): InvitePreview {
        val res = account.invokePublic("invite-preview", buildJsonObject { put("code", code) })
        return InvitePreview(
            kind = res.str("kind") ?: "friend",
            inviterNickname = res.str("inviter_nickname"),
            valid = res["valid"]?.jsonPrimitive?.contentOrNull == "true",
            challengeId = res.str("challenge_id"),
            appLabel = res.str("app_label"), appPackage = res.str("app_package"),
            days = res.str("days")?.toIntOrNull(), criterion = res.str("criterion"), bet = res.str("bet")?.let { Presets.BET.decode(context, it) },
            state = res.str("state") ?: "open", gathered = res.str("gathered")?.toIntOrNull(),
            dayStartAt = res.str("day_start_at")?.let(Instant::parse),
        )
    }

    /** 초대 수락. 도전 링크는 앱과 목표를 함께 보내요. connectOnly면 도전에는 참여하지 않고 만든 사람과 연결만 해요. */
    suspend fun accept(
        code: String, app: String? = null, appLabel: String? = null, goal: Int? = null, baseline: Double? = null,
        okBlocked: Boolean = false, connectOnly: Boolean = false,
    ): Friend? {
        val res = account.invoke("invite-accept", buildJsonObject {
            put("code", code)
            if (okBlocked) put("ok_blocked", true)
            if (connectOnly) put("connect_only", true)
            if (app != null) { put("app", app); put("app_label", appLabel ?: app) }
            goal?.let { put("goal", it) }
            baseline?.let { put("baseline", it) }
        })
        val f = (res["friend"] as? JsonObject) ?: return null
        return Friend(f.str("id").orEmpty(), f.str("nickname").orEmpty())
    }

    suspend fun remove(id: String) { account.invoke("friend-remove", buildJsonObject { put("user_id", id) }) }
    suspend fun block(id: String) { account.invoke("friend-block", buildJsonObject { put("user_id", id) }) }

    /** 응원. 하루 1번을 넘기면 ApiException(CHEER_LIMIT) */
    suspend fun cheer(to: String, text: String) {
        account.invoke("cheer-send", buildJsonObject { put("to_user", to); put("text", Presets.CHEER.encode(context, text)) })
    }

    suspend fun report(target: String, reason: String, cheerId: String? = null) {
        account.invoke("report", buildJsonObject {
            put("target_user", target); put("reason", reason); if (cheerId != null) put("cheer_id", cheerId)
        })
    }

    private fun JsonObject.str(k: String): String? = this[k]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

    companion object {
        @Volatile private var instance: SocialRepository? = null
        fun get(context: Context): SocialRepository =
            instance ?: synchronized(this) { instance ?: SocialRepository(context.applicationContext, AccountRepository.get(context)).also { instance = it } }

        /** 초대 링크에서 코드 꺼내기: https://도메인/i/{code} */
        /** Play 설치 리퍼러 "invite=CODE"에서 코드 꺼내기(개발 스펙 8.5) */
        fun codeFromReferrer(referrer: String?): String? =
            referrer?.split('&')?.firstOrNull { it.startsWith("invite=") }?.substringAfter("=")
                ?.takeIf { it.matches(Regex("[A-Za-z0-9]{8}")) }?.uppercase()

        fun codeFromLink(path: String?): String? =
            path?.trimEnd('/')?.substringAfterLast("/i/", "")?.takeIf { it.matches(Regex("[A-Za-z0-9]{8}")) }?.uppercase()
    }
}
