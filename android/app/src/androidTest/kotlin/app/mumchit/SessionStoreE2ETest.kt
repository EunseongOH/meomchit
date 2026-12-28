package app.mumchit

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mumchit.core.account.EncryptedSessionManager
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** 로그인 정보 저장: 실제 Keystore로 암호화하고, 예전 버전의 로그인 정보를 로그아웃 없이 옮겨요. */
@RunWith(AndroidJUnit4::class)
class SessionStoreE2ETest {
    private val ctx: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val session = UserSession(accessToken = "access-1", refreshToken = "refresh-1", expiresIn = 3600, tokenType = "bearer", user = null)

    @Test
    fun oldSessionMovesAndStaysEncrypted() = runBlocking {
        val prefs = ctx.getSharedPreferences("mumchit_session_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val old = MemorySessionManager(session)
        val store = EncryptedSessionManager(ctx, old, "session_test")

        assertEquals("refresh-1", store.loadSession().refreshToken)
        assertNull("옮긴 뒤 예전 것은 지워요", old.loadSessionOrNull())
        assertFalse("그대로 읽히지 않아요", prefs.all.values.any { "refresh-1" in it.toString() })
        // 앱을 다시 켠 것처럼 새로 만들어도 읽혀요
        assertEquals("access-1", EncryptedSessionManager(ctx, old, "session_test").loadSession().accessToken)

        prefs.edit().putString("sealed", "AAAA").commit()
        assertNull("풀 수 없으면 로그인하지 않은 것으로 봐요", store.loadSessionOrNull())
        store.saveSession(session)
        assertEquals("access-1", store.loadSession().accessToken)
        store.deleteSession()
        assertNull(store.loadSessionOrNull())
    }
}
