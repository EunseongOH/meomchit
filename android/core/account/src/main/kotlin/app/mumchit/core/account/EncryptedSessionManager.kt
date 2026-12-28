package app.mumchit.core.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.exception.NoSessionFoundException
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 로그인 정보를 Android Keystore 키로 암호화해서 둬요. 키는 휴대폰 밖으로 나가지 않아서 파일만 복사해서는 쓸 수 없어요.
 * 예전 버전이 암호화하지 않고 둔 로그인 정보([plain])는 처음 읽을 때 옮기고 지워요.
 * Keystore가 고장 난 휴대폰에서는 로그아웃되지 않게 [plain]을 그대로 써요.
 */
class EncryptedSessionManager(
    context: Context,
    private val plain: SessionManager,
    private val name: String = "session",
) : SessionManager {
    private val prefs = context.getSharedPreferences("mumchit_$name", Context.MODE_PRIVATE)
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    override suspend fun saveSession(session: UserSession) = withContext(Dispatchers.IO) {
        try {
            val sealed = encrypt(json.encodeToString(UserSession.serializer(), session))
            prefs.edit(commit = true) { putString(KEY, sealed) }
            plain.deleteSession()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            plain.saveSession(session)
            prefs.edit(commit = true) { remove(KEY) }
        }
    }

    override suspend fun loadSession(): UserSession = withContext(Dispatchers.IO) {
        val sealed = prefs.getString(KEY, null)
        if (sealed == null) {
            plain.loadSession().also { saveSession(it) }
        } else {
            // 풀 수 없으면 로그인하지 않은 것으로 봐요. 다시 로그인하면 새로 저장해요.
            runCatching { json.decodeFromString(UserSession.serializer(), decrypt(sealed)) }.getOrElse { throw NoSessionFoundException() }
        }
    }

    override suspend fun deleteSession() = withContext(Dispatchers.IO) {
        prefs.edit(commit = true) { remove(KEY) }
        plain.deleteSession()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val alias = "mumchit_$name"
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    /** 앞 12바이트는 암호화할 때마다 새로 만드는 IV예요. */
    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(sealed: String): String {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE)) }
        return String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE))
    }

    private companion object {
        const val KEY = "sealed"
        const val KEYSTORE = "AndroidKeyStore"
        const val AES_GCM = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
