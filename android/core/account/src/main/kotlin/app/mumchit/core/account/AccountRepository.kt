package app.mumchit.core.account

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.data.Event
import app.mumchit.core.data.SettingsStore
import app.mumchit.core.data.Track
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.createDefaultSettingsKey
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.Kakao
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.statement.readRawBytes
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID
import kotlin.time.Instant

/** 서버가 돌려준 오류. code는 개발 스펙 10장의 오류 코드예요. */
class ApiException(val code: String, val status: Int) : Exception(code)

/** 로그인 뒤 어디로 갈지 */
sealed interface AfterLogin {
    /** 프로필이 없어요: 약관 동의 → 닉네임(서버가 정한 닉네임을 미리 채워요) */
    data object NeedsProfile : AfterLogin
    /** 기기 등록까지 끝났어요. backup이 있으면 백업 제안을 보여줄 수 있어요. */
    data class Ready(val backup: BackupInfo?) : AfterLogin
}

data class BackupInfo(val createdAt: String, val days: Int?, val apps: Int?)

data class Consent(val item: String, val version: String, val agreed: Boolean)

/** 내 정보 내려받기 요청. 준비되면 7일 동안 받을 수 있어요. */
@Serializable
data class ExportRequest(val status: String, @SerialName("expires_at") val expiresAt: String? = null) {
    fun isReady(now: Instant): Boolean = status == "ready" && expiresAt != null && Instant.parse(expiresAt) > now
    val isPreparing: Boolean get() = status == "queued" || status == "working"
}

/** 보호자에게 부탁한 기록. url은 보호자에게 보내는 링크, secret은 이 휴대폰에만 있어요. */
data class GuardianAsk(val id: String, val secret: String, val url: String)

/** 나에게 온 보호자 동의 부탁. mailHint가 있으면 동의 메일을 보냈고 답을 기다리는 중이에요. */
data class GuardianTodo(val id: String, val mailHint: String?)

enum class LoginProvider { KAKAO, NAVER, GOOGLE }

private val Context.accountStore by preferencesDataStore(name = "account")

/** supabase-kt가 기본으로 쓰는 저장소. 예전 버전의 로그인 정보가 여기 있어요. */
@OptIn(SupabaseInternal::class)
private fun plainSessions(url: String) = SettingsSessionManager(
    key = "${createDefaultSettingsKey(url.substringAfter("//"))}-${SettingsSessionManager.SETTINGS_KEY}",
)

/**
 * 계정과 서버 쓰기. 멈칫 판정(engine)은 이 클래스를 부르지 않아요.
 * 서버 쓰기는 모두 Edge Function으로 하고, 요청마다 x-request-id를 붙여 중복을 막아요.
 */
class AccountRepository private constructor(private val context: Context) {

    private val providerKey = stringPreferencesKey("provider")
    private val deviceKey = stringPreferencesKey("device_id")
    private val nicknameKey = stringPreferencesKey("nickname")
    private val marketingKey = androidx.datastore.preferences.core.booleanPreferencesKey("marketing")
    private val lastBackupKey = longPreferencesKey("last_backup_at")
    private val lastBackupSizeKey = longPreferencesKey("last_backup_size")
    private val autoBackupKey = booleanPreferencesKey("auto_backup")
    private val otherDeviceKey = booleanPreferencesKey("other_device")
    private val inviteKey = stringPreferencesKey("pending_invite")
    private val fcmKey = stringPreferencesKey("fcm_token")
    private val visibilityKey = stringPreferencesKey("visibility")
    private val sentLangKey = stringPreferencesKey("sent_lang")
    private val sentTzKey = stringPreferencesKey("sent_tz")
    private val sentDayStartKey = intPreferencesKey("sent_day_start")
    private val under14Key = booleanPreferencesKey("under14")
    private val guardianIdKey = stringPreferencesKey("guardian_id")
    private val guardianSecretKey = stringPreferencesKey("guardian_secret")
    private val guardianUrlKey = stringPreferencesKey("guardian_url")
    private val json = Json { ignoreUnknownKeys = true }
    private val http by lazy { HttpClient(OkHttp) }

    /** 설정값이 없으면 null. 화면은 "준비 중"을 보여줘요. */
    val client: SupabaseClient? = if (AccountConfig.serverReady) {
        createSupabaseClient(AccountConfig.supabaseUrl, AccountConfig.supabaseAnonKey) {
            install(Auth) { sessionManager = EncryptedSessionManager(context, plainSessions(AccountConfig.supabaseUrl)) }
            install(Postgrest)
        }
    } else null

    private val notReady = MutableStateFlow<SessionStatus>(SessionStatus.NotAuthenticated(isSignOut = false))
    val sessionStatus: StateFlow<SessionStatus> get() = client?.auth?.sessionStatus ?: notReady

    val provider: Flow<LoginProvider?> = context.accountStore.data.map { p ->
        p[providerKey]?.let { runCatching { LoginProvider.valueOf(it) }.getOrNull() }
    }

    /** 마지막으로 서버에서 받은 닉네임. 계정 화면에 보여줘요. */
    val nickname: Flow<String?> = context.accountStore.data.map { it[nicknameKey] }

    /** 이 기기에서 마지막으로 올린 백업(시각, 크기) */
    val lastBackup: Flow<Pair<Long, Long>?> = context.accountStore.data.map { p ->
        p[lastBackupKey]?.let { it to (p[lastBackupSizeKey] ?: 0L) }
    }
    val autoBackup: Flow<Boolean> = context.accountStore.data.map { it[autoBackupKey] ?: true }

    /** 다른 휴대폰에서 로그인해서 이 기기가 기록 기기가 아니게 됐어요(OtherDeviceLogin). */
    val otherDevice: Flow<Boolean> = context.accountStore.data.map { it[otherDeviceKey] ?: false }

    /** 친구에게 보여줄 기록(기능 명세 7.3). 서버에 올린 마지막 값을 기기에도 둬요. */
    val visibility: Flow<String> = context.accountStore.data.map { it[visibilityKey] ?: "challenge_only" }

    /** 공개 범위를 서버에 올려요. 서버 쓰기는 Edge Function으로만 해요. */
    suspend fun updateSettings(visibility: String) {
        call("settings-update", buildJsonObject {
            put("visibility", visibility)
        })
        context.accountStore.edit { it[visibilityKey] = visibility }
    }

    /**
     * 앱 언어, 휴대폰 시간대, 하루 시작 시간이 바뀌었으면 서버에도 알려요. 언어에 따라 주고받을 수 있는 표현이 다르고,
     * 시간대와 하루 시작 시간에 따라 도전의 하루가 달라요. 로그인하기 전에 바꿨거나, 오프라인이었거나, 백업에서 불러온 값도 여기서 맞춰요.
     */
    suspend fun syncSettings() {
        client?.auth?.awaitInitialization() // 저장된 로그인 정보를 다 읽은 뒤에 봐요
        if (!isLoggedIn) return
        val lang = AppLanguage.of(context)
        val tz = java.util.TimeZone.getDefault().id
        val sent = context.accountStore.data.first()
        val dayStart = SettingsStore(context).settings.first().dayStartMin
        if (sent[sentLangKey] == lang && sent[sentTzKey] == tz && sent[sentDayStartKey] == dayStart) return
        call("settings-update", buildJsonObject { put("lang", lang); put("tz", tz); put("day_start_min", dayStart) })
        context.accountStore.edit { it[sentLangKey] = lang; it[sentTzKey] = tz; it[sentDayStartKey] = dayStart }
    }

    /** 혜택 소식(광고성 알림) 받기. 서버에 남긴 마지막 동의나 철회를 기기에도 둬요. */
    val marketing: Flow<Boolean> = context.accountStore.data.map { it[marketingKey] ?: false }

    /** 보호자 동의로 가입한 계정이에요. 광고성 알림과 유료 안내를 보여주지 않아요. */
    val under14: Flow<Boolean> = context.accountStore.data.map { it[under14Key] ?: false }

    suspend fun setMarketing(on: Boolean) {
        call("settings-update", buildJsonObject { put("marketing", on) })
        context.accountStore.edit { it[marketingKey] = on }
    }

    suspend fun setAutoBackup(on: Boolean) { context.accountStore.edit { it[autoBackupKey] = on } }
    suspend fun clearOtherDevice() { context.accountStore.edit { it.remove(otherDeviceKey) } }

    val isLoggedIn: Boolean get() = client?.auth?.currentSessionOrNull() != null

    /** 백업 올리기: 서명 URL을 받아 gzip 파일을 PUT해요. */
    suspend fun uploadBackup(bytes: ByteArray, days: Int, apps: Int) {
        val res = call("backup-upload-url", buildJsonObject {
            put("size_bytes", bytes.size); put("days", days); put("apps", apps)
        })
        val url = res.string("signed_url") ?: throw ApiException("INTERNAL", 500)
        val put = http.put(url) {
            header("x-upsert", "true")
            contentType(ContentType("application", "gzip"))
            setBody(bytes)
        }
        if (!put.status.isSuccess()) throw ApiException("UPLOAD_FAILED", put.status.value)
        context.accountStore.edit {
            it[lastBackupKey] = System.currentTimeMillis()
            it[lastBackupSizeKey] = bytes.size.toLong()
        }
    }

    /** 백업 내려받기. 없으면 ApiException(NO_BACKUP) */
    suspend fun downloadBackup(): ByteArray {
        val res = call("backup-download-url", buildJsonObject { })
        val url = res.string("signed_url") ?: throw ApiException("NO_BACKUP", 404)
        val get = http.get(url)
        if (!get.status.isSuccess()) throw ApiException("NO_BACKUP", get.status.value)
        return get.readRawBytes()
    }

    /** 내 정보 내려받기 예약. 30일 안에 다시 하면 ApiException(EXPORT_COOLDOWN) */
    suspend fun requestExport() {
        call("export-request", buildJsonObject { })
    }

    /** 가장 최근 내려받기 요청. 없으면 null */
    suspend fun latestExport(): ExportRequest? = requireClient().from("export_requests").select {
        order("created_at", Order.DESCENDING)
        limit(1)
    }.decodeList<ExportRequest>().firstOrNull()

    /** 준비된 내 정보 파일(zip) 받기. 없거나 7일이 지났으면 ApiException(NO_EXPORT) */
    suspend fun downloadExport(): ByteArray {
        val url = call("export-download-url", buildJsonObject { }).string("signed_url") ?: throw ApiException("NO_EXPORT", 404)
        val get = http.get(url)
        if (!get.status.isSuccess()) throw ApiException("NO_EXPORT", get.status.value)
        return get.readRawBytes()
    }

    /** 살아 있음 신호. 기록 기기가 아니면 다른 휴대폰 로그인으로 표시해요. */
    suspend fun heartbeat(accessibilityOn: Boolean) {
        try {
            call("heartbeat", buildJsonObject { put("device_id", deviceId()); put("accessibility_on", accessibilityOn) })
            clearOtherDevice()
        } catch (e: ApiException) {
            if (e.code == "NOT_RECORD_DEVICE") context.accountStore.edit { it[otherDeviceKey] = true } else throw e
        }
    }

    private fun requireClient() = client ?: throw ApiException("NOT_CONFIGURED", 0)

    suspend fun deviceId(): String {
        context.accountStore.data.first()[deviceKey]?.let { return it }
        val id = UUID.randomUUID().toString()
        context.accountStore.edit { it[deviceKey] = id }
        return id
    }

    /** 카카오, 구글: id_token으로 Supabase 로그인 */
    suspend fun signInWithIdToken(provider: LoginProvider, idToken: String): AfterLogin {
        val c = requireClient()
        c.auth.signInWith(IDToken) {
            this.idToken = idToken
            this.provider = if (provider == LoginProvider.KAKAO) Kakao else Google
        }
        return afterLogin(provider)
    }

    /** 네이버: auth-naver 함수가 만들어 준 세션을 가져와요(개발 스펙 8.1의 2안). */
    suspend fun signInWithNaver(accessToken: String): AfterLogin {
        val c = requireClient()
        importSession(c, call("auth-naver", buildJsonObject { put("access_token", accessToken) }, authorized = false))
        return afterLogin(LoginProvider.NAVER)
    }

    /** 앱 심사자 전용 계정(auth-review 함수). 서버에 비밀 값이 없으면 늘 실패해요. */
    suspend fun signInForReview(id: String, password: String): AfterLogin {
        val c = requireClient()
        importSession(c, call("auth-review", buildJsonObject { put("id", id); put("password", password) }, authorized = false))
        return afterLogin(null)
    }

    private suspend fun importSession(c: SupabaseClient, res: JsonObject) {
        val session = UserSession(
            accessToken = res.string("access_token")!!,
            refreshToken = res.string("refresh_token")!!,
            expiresIn = res["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600,
            tokenType = "bearer",
            user = null,
        )
        c.auth.importSession(session)
        c.auth.retrieveUserForCurrentSession(updateSession = true)
    }

    private suspend fun afterLogin(provider: LoginProvider?): AfterLogin {
        context.accountStore.edit { if (provider != null) it[providerKey] = provider.name else it.remove(providerKey) }
        return try {
            registerDevice()
        } catch (e: ApiException) {
            if (e.code == "PROFILE_REQUIRED") AfterLogin.NeedsProfile else throw e
        }
    }

    /** nickname-suggest: 겹치지 않는 닉네임 후보. 실패하면 빈 값이에요(빈 값으로 보내면 서버가 정해요). */
    suspend fun suggestNickname(): String = runCatching {
        call("nickname-suggest", buildJsonObject { put("lang", AppLanguage.of(context)) }).string("nickname")
    }.getOrNull().orEmpty()

    /** nickname-change: 설정에서 닉네임 바꾸기 */
    suspend fun changeNickname(nickname: String) {
        val res = call("nickname-change", buildJsonObject { put("nickname", nickname.trim()) })
        res.string("nickname")?.let { n -> context.accountStore.edit { it[nicknameKey] = n } }
    }

    /** profile-setup: 약관 동의와 닉네임. 끝나면 기기를 등록해요. */
    suspend fun setupProfile(nickname: String, consents: List<Consent>, guardian: GuardianAsk? = null): AfterLogin {
        call("profile-setup", buildJsonObject {
            guardian?.let { g -> put("guardian", buildJsonObject { put("id", g.id); put("secret", g.secret) }) }
            put("nickname", nickname.trim())
            put("lang", AppLanguage.of(context))
            put("consents", buildJsonArray {
                consents.forEach { c ->
                    add(buildJsonObject { put("item", c.item); put("version", c.version); put("agreed", c.agreed) })
                }
            })
        })
        consents.firstOrNull { it.item == "marketing" }?.let { c -> context.accountStore.edit { it[marketingKey] = c.agreed } }
        if (guardian != null) clearGuardian()
        return registerDevice()
    }

    /** 이 휴대폰에서 보호자에게 부탁한 기록. 가입하기 전이라 서버에는 계정이 없어요. */
    val guardianAsk: Flow<GuardianAsk?> = context.accountStore.data.map { p ->
        val id = p[guardianIdKey]
        val secret = p[guardianSecretKey]
        val url = p[guardianUrlKey]
        if (id != null && secret != null && url != null) GuardianAsk(id, secret, url) else null
    }

    /** 보호자에게 보낼 동의 링크를 만들어요. 메일 설정이 아직이면 ApiException(GUARDIAN_NOT_READY) */
    suspend fun createGuardianAsk(): GuardianAsk {
        val res = call("guardian-request", buildJsonObject { put("action", "create"); put("lang", AppLanguage.of(context)) }, authorized = false)
        val ask = GuardianAsk(res.string("id")!!, res.string("secret")!!, res.string("url")!!)
        context.accountStore.edit { it[guardianIdKey] = ask.id; it[guardianSecretKey] = ask.secret; it[guardianUrlKey] = ask.url }
        return ask
    }

    /** 초대한 사람에게 앱 알림으로 바로 부탁해요. */
    suspend fun askInviter(ask: GuardianAsk, inviteCode: String) {
        call("guardian-request", buildJsonObject {
            put("action", "ask_inviter"); put("id", ask.id); put("secret", ask.secret); put("invite", inviteCode)
        }, authorized = false)
    }

    /** 보호자의 답: pending, agreed, refused, expired, canceled */
    suspend fun guardianStatus(ask: GuardianAsk): String = try {
        call("guardian-request", buildJsonObject { put("action", "status"); put("id", ask.id); put("secret", ask.secret) }, authorized = false)
            .string("status") ?: "pending"
    } catch (e: ApiException) {
        if (e.code == "GUARDIAN_CLOSED") "expired" else throw e
    }

    suspend fun clearGuardian() {
        context.accountStore.edit { it.remove(guardianIdKey); it.remove(guardianSecretKey); it.remove(guardianUrlKey) }
    }

    /** 나에게 온 보호자 동의 부탁(초대한 사람이 보호자일 때) */
    suspend fun guardianAsksForMe(): List<GuardianTodo> {
        val now = kotlin.time.Clock.System.now()
        return requireClient().from("guardian_requests")
            .select(io.github.jan.supabase.postgrest.query.Columns.raw("id, status, mail_hint, expires_at")) { filter { eq("status", "pending") } }
            .decodeList<GuardianRow>().filter { Instant.parse(it.expiresAt) > now }.map { GuardianTodo(it.id, it.mailHint) }
    }

    @Serializable private data class GuardianRow(val id: String, @SerialName("mail_hint") val mailHint: String? = null, @SerialName("expires_at") val expiresAt: String)

    /** 앱에서 보호자로 답하기. 동의 메일을 보내고, 그 메일의 버튼을 눌러야 끝나요. */
    suspend fun refuseGuardian(id: String) {
        call("guardian-respond", buildJsonObject { put("id", id); put("agree", false) })
    }

    suspend fun mailGuardian(id: String, email: String) {
        call("guardian-respond", buildJsonObject { put("id", id); put("agree", true); put("email", email) })
    }

    suspend fun mailGuardianAgain(id: String) {
        call("guardian-respond", buildJsonObject { put("id", id); put("agree", true); put("resend", true) })
    }

    /** 나에게 온 부탁의 지금 상태: pending, agreed, refused, canceled. 지워졌으면 null */
    suspend fun guardianAskState(id: String): String? = requireClient().from("guardian_requests")
        .select(io.github.jan.supabase.postgrest.query.Columns.raw("status")) { filter { eq("id", id) } }
        .decodeList<GuardianState>().firstOrNull()?.status

    @Serializable private data class GuardianState(val status: String)

    /** 만 14세 미만이라 가입하지 않을 때, 방금 받은 로그인 정보를 서버에서 지우고 로그아웃해요. */
    suspend fun cancelSignup() {
        call("signup-cancel", buildJsonObject { })
        signOut()
    }

    suspend fun registerDevice(): AfterLogin.Ready {
        val res = call("device-register", buildJsonObject {
            put("device_id", deviceId())
            context.accountStore.data.first()[fcmKey]?.let { put("fcm_token", it) }
            put("platform", "android")
            put("lang", AppLanguage.of(context))
            put("app_version", appVersion())
        })
        val backup = (res["backup"] as? JsonObject)?.let { b ->
            BackupInfo(
                createdAt = b.string("created_at").orEmpty(),
                days = b["days"]?.jsonPrimitive?.contentOrNull?.toIntOrNull(),
                apps = b["apps"]?.jsonPrimitive?.contentOrNull?.toIntOrNull(),
            )
        }
        res.string("nickname")?.let { n -> context.accountStore.edit { it[nicknameKey] = n } }
        res["marketing"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()?.let { m -> context.accountStore.edit { it[marketingKey] = m } }
        res["under14"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()?.let { u -> context.accountStore.edit { it[under14Key] = u }; if (u) Track.stopForChild() }
        context.accountStore.edit { it.remove(otherDeviceKey); it[sentLangKey] = AppLanguage.of(context) }
        return AfterLogin.Ready(backup)
    }

    suspend fun signOut() {
        // 로그아웃한 휴대폰에는 알림이 오지 않게 해요. 연결이 안 돼도 로그아웃은 해요.
        if (isLoggedIn) runCatching {
            withTimeoutOrNull(3_000) { call("device-signout", buildJsonObject { put("device_id", deviceId()) }) }
        }
        runCatching { client?.auth?.signOut() }
        context.accountStore.edit {
            it.remove(providerKey)
            it.remove(nicknameKey)
            it.remove(marketingKey)
            it.remove(under14Key)
            it.remove(sentLangKey)
            it.remove(sentTzKey)
            it.remove(sentDayStartKey)
        }
    }

    /** 탈퇴. 성공하면 세션을 끝내요. 이 기기의 기록을 지울지는 화면에서 정해요. */
    suspend fun deleteAccount() {
        call("account-delete", buildJsonObject { put("confirm_text", AccountRules.DELETE_CONFIRM) })
        signOut()
    }

    private fun appVersion(): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    /** 구매 확인(billing-verify). 서버가 확인한 뒤의 권한을 돌려줘요. 실패하면 ApiException(PURCHASE_INVALID) */
    suspend fun verifyPurchase(token: String, productId: String): app.mumchit.core.model.entitlement.Entitlements? {
        val res = call("billing-verify", buildJsonObject { put("purchase_token", token); put("product_id", productId) })
        return entitlementsOf(res)
    }

    /** 무료 공개로 결제 없이 시작하기(plan-start). 끝났으면 ApiException(OFFER_CLOSED) */
    suspend fun startOpenPlan(productId: String): app.mumchit.core.model.entitlement.Entitlements? =
        entitlementsOf(call("plan-start", buildJsonObject { put("product_id", productId) }))

    private fun entitlementsOf(res: JsonObject) = (res["entitlements"] as? JsonObject)?.let {
        runCatching { json.decodeFromJsonElement(app.mumchit.core.model.entitlement.Entitlements.serializer(), it) }.getOrNull()
    }

    /** 내가 보낼 수 있는 함수 호출. 친구 기능(SocialRepository)이 써요. */
    internal suspend fun invoke(fn: String, body: JsonObject): JsonObject = call(fn, body)
    internal suspend fun invokePublic(fn: String, body: JsonObject): JsonObject = call(fn, body, authorized = false)
    internal fun requireSupabase(): SupabaseClient = requireClient()
    internal fun userId(): String? = client?.auth?.currentUserOrNull()?.id

    /** 알림 대상 ID(Firebase 설치 ID)가 바뀌면 저장하고, 로그인 중이면 서버에도 알려요. 서버 칸 이름은 fcm_token 그대로예요. */
    suspend fun updateFcmToken(token: String) {
        context.accountStore.edit { it[fcmKey] = token }
        if (isLoggedIn) runCatching { registerDevice() }
    }

    /** 다른 휴대폰에서 로그인했다는 알림은 새 휴대폰에도 와요. 물러난 기기([previous])가 이 기기일 때만 표시해요. */
    suspend fun markOtherDevice(previous: String?): Boolean {
        if (previous != null && previous != deviceId()) return false
        context.accountStore.edit { it[otherDeviceKey] = true }
        return true
    }

    /** 초대 링크로 앱이 열렸을 때 받은 코드. 로그인과 닉네임을 마친 뒤 보여줘요. */
    val pendingInvite: Flow<String?> = context.accountStore.data.map { it[inviteKey] }
    suspend fun setPendingInvite(code: String?) {
        context.accountStore.edit { if (code == null) it.remove(inviteKey) else it[inviteKey] = code }
    }

    /** 이용 기록 보내기(EventUpload). 로그인했어도 계정 토큰을 붙이지 않아서 누구의 기록인지 서버도 몰라요. */
    internal suspend fun sendEvents(body: JsonObject) { post("events-ingest", body, authorized = false) }

    private suspend fun call(fn: String, body: JsonObject, authorized: Boolean = true): JsonObject = try {
        post(fn, body, authorized).also { trackCall(fn, body, "ok") }
    } catch (e: ApiException) {
        trackCall(fn, body, e.code)
        throw e
    } catch (e: java.io.IOException) {
        trackCall(fn, body, "NETWORK")
        throw e
    }

    /** 이용자가 눌러서 부른 요청만 남겨요. 보낸 내용은 남기지 않고, 수락했는지와 도전의 기간, 기준만 남겨요. */
    private fun trackCall(fn: String, body: JsonObject, result: String) {
        if (fn !in TRACKED) return
        val accept = (body["accept"] ?: body["approve"])?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
        Track.log(Event.SERVER_ACTION, "action" to fn, "result" to result, "accept" to accept,
            "days" to body["days"]?.jsonPrimitive?.longOrNull.takeIf { fn == "challenge-create" }, "criterion" to body.string("criterion"))
    }

    /** Edge Function 호출. 오류는 ApiException(code)으로 바꿔요. */
    private suspend fun post(fn: String, body: JsonObject, authorized: Boolean): JsonObject {
        val c = requireClient()
        val token = if (authorized) c.auth.currentAccessTokenOrNull() ?: throw ApiException("UNAUTHENTICATED", 401) else AccountConfig.supabaseAnonKey
        val res = http.post("${AccountConfig.supabaseUrl}/functions/v1/$fn") {
            header("apikey", AccountConfig.supabaseAnonKey)
            header("authorization", "Bearer $token")
            header("x-request-id", UUID.randomUUID().toString())
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val text = res.bodyAsText()
        if (!res.status.isSuccess()) throw ApiException(AccountRules.errorCode(text) ?: "INTERNAL", res.status.value)
        return runCatching { json.parseToJsonElement(text).jsonObject }.getOrDefault(JsonObject(emptyMap()))
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonElement)?.jsonPrimitive?.contentOrNull

    companion object {
        @Volatile private var instance: AccountRepository? = null
        fun get(context: Context): AccountRepository =
            instance ?: synchronized(this) { instance ?: AccountRepository(context.applicationContext).also { instance = it } }

        /** 이용 기록에 남기는 요청 */
        private val TRACKED = setOf(
            "profile-setup", "nickname-change", "invite-create", "invite-accept", "friend-remove", "friend-block", "cheer-send", "report",
            "challenge-create", "challenge-invite", "challenge-remove", "challenge-respond", "challenge-start", "challenge-cancel", "challenge-forfeit",
            "unlock-request", "unlock-vote", "unlock-cancel", "backup-upload-url", "backup-download-url", "export-request", "account-delete",
        )

        /** 약관 버전. 본문을 바꾸면 올려요. */
        const val TERMS_VERSION = "2026-12-25"
    }
}
