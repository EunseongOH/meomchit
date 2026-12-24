package app.mumchit.feature.account

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import app.mumchit.core.account.AccountConfig
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.common.KakaoSdk
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.user.UserApiClient
import com.navercorp.nid.NidOAuth
import com.navercorp.nid.core.data.datastore.NidOAuthInitializingCallback
import com.navercorp.nid.oauth.util.NidOAuthCallback
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 사용자가 로그인 창을 닫았어요. 오류 문구를 보여주지 않아요. */
class LoginCanceled : Exception()

/** 공급자 SDK에서 토큰만 받아와요. Supabase 로그인은 AccountRepository가 해요. */
internal object LoginSdks {
    private var kakaoInit = false

    /** 카카오 로그인과 카카오톡 공유가 같이 써요. 여러 번 불러도 한 번만 초기화해요. */
    fun ensureKakao(context: android.content.Context) {
        if (!kakaoInit) {
            KakaoSdk.init(context.applicationContext, AccountConfig.kakaoAppKey)
            kakaoInit = true
        }
    }
    private var naverInit = false

    /** 카카오 OIDC id_token. 카카오톡이 있으면 카카오톡으로, 없거나 실패하면 카카오 계정으로 */
    suspend fun kakaoIdToken(activity: Activity): String {
        ensureKakao(activity)
        val api = UserApiClient.instance
        val token = if (api.isKakaoTalkLoginAvailable(activity)) {
            try {
                kakao { cb -> api.loginWithKakaoTalk(activity, callback = cb) }
            } catch (e: LoginCanceled) {
                throw e
            } catch (_: Exception) {
                kakao { cb -> api.loginWithKakaoAccount(activity, callback = cb) }
            }
        } else {
            kakao { cb -> api.loginWithKakaoAccount(activity, callback = cb) }
        }
        return token.idToken ?: error("카카오 OpenID Connect가 꺼져 있어요")
    }

    private suspend fun kakao(start: ((OAuthToken?, Throwable?) -> Unit) -> Unit): OAuthToken =
        suspendCancellableCoroutine { cont ->
            start { token, error ->
                when {
                    error is ClientError && error.reason == ClientErrorCause.Cancelled -> cont.resumeWithException(LoginCanceled())
                    error != null -> cont.resumeWithException(error)
                    token != null -> cont.resume(token)
                    else -> cont.resumeWithException(IllegalStateException("no token"))
                }
            }
        }

    /** 네이버 access token. 5.11부터 초기화가 비동기라서 끝날 때까지 기다린 뒤 로그인해요. */
    suspend fun naverAccessToken(activity: Activity): String {
        if (!naverInit) {
            suspendCancellableCoroutine { cont ->
                NidOAuth.initialize(activity.applicationContext, AccountConfig.naverClientId, AccountConfig.naverClientSecret,
                    activity.getString(R.string.app_name_for_naver), object : NidOAuthInitializingCallback {
                        override fun onSuccess() { if (cont.isActive) cont.resume(Unit) }
                        override fun onFailure(e: Exception) { if (cont.isActive) cont.resumeWithException(e) }
                    })
            }
            naverInit = true
        }
        return suspendCancellableCoroutine { cont ->
            NidOAuth.requestLogin(activity, object : NidOAuthCallback {
                override fun onSuccess() {
                    val t = NidOAuth.getAccessToken()
                    if (!cont.isActive) return
                    if (t != null) cont.resume(t) else cont.resumeWithException(IllegalStateException("no token"))
                }
                override fun onFailure(errorCode: String, errorDesc: String) {
                    if (!cont.isActive) return
                    // 사용자가 닫으면 user_cancel이에요. 그 밖은 오류예요.
                    cont.resumeWithException(if (errorCode == "user_cancel") LoginCanceled() else IllegalStateException("naver $errorCode"))
                }
            })
        }
    }

    /** 구글 id_token(Credential Manager) */
    suspend fun googleIdToken(activity: Activity): String {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(AccountConfig.googleWebClientId)
            .setFilterByAuthorizedAccounts(false)
            .build()
        val manager = CredentialManager.create(activity)
        val result = try {
            manager.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        } catch (_: GetCredentialCancellationException) {
            throw LoginCanceled()
        } catch (_: androidx.credentials.exceptions.NoCredentialException) {
            // 기기에 고를 계정이 바로 안 잡히면 구글 로그인 창(계정 고르기와 추가)으로 한 번 더 열어요.
            try {
                val button = com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(AccountConfig.googleWebClientId).build()
                manager.getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(button).build())
            } catch (_: GetCredentialCancellationException) {
                throw LoginCanceled()
            }
        }
        val cred = result.credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleIdTokenCredential.createFrom(cred.data).idToken
        }
        error("unexpected credential")
    }
}
