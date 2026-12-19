package app.mumchit.feature.account

import android.content.Context
import android.content.Context.MODE_PRIVATE
import app.mumchit.core.account.SocialRepository
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener

/**
 * 링크로 설치했을 때 Play 설치 리퍼러에서 초대 코드를 읽어요(개발 스펙 8.5). 처음 한 번만 확인해요.
 * 리퍼러에는 초대 코드만 담겨요.
 */
object Referrer {
    private const val PREFS = "referrer"
    private const val KEY_DONE = "checked"

    fun check(context: Context, onCode: (String) -> Unit) {
        val prefs = context.getSharedPreferences(PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return
        val client = InstallReferrerClient.newBuilder(context).build()
        client.startConnection(object : InstallReferrerStateListener {
            override fun onInstallReferrerSetupFinished(code: Int) {
                if (code == InstallReferrerClient.InstallReferrerResponse.OK) {
                    runCatching { client.installReferrer.installReferrer }.getOrNull()
                        ?.let(SocialRepository::codeFromReferrer)?.let(onCode)
                }
                if (code != InstallReferrerClient.InstallReferrerResponse.SERVICE_UNAVAILABLE) {
                    prefs.edit().putBoolean(KEY_DONE, true).apply()
                }
                runCatching { client.endConnection() }
            }
            override fun onInstallReferrerServiceDisconnected() = Unit
        })
    }
}
