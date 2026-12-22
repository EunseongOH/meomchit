package app.mumchit.core.data

import android.content.Context
import android.os.Build
import java.io.File

/**
 * 테스트 중 앱이나 접근성 서비스가 멈춘 원인을 기기 안에 남겨요. 밖으로 보내지 않아요.
 * 설정 > 오류 기록 복사하기로 사용자가 직접 복사해서 전해 줄 수 있어요.
 */
object CrashLog {
    private const val NAME = "last_error.txt"
    private const val MAX = 16_000

    private fun file(context: Context) = File(context.applicationContext.filesDir, NAME)

    fun write(context: Context, where: String, t: Throwable) {
        runCatching {
            val text = buildString {
                append(where).append(" | ").append(java.util.Date()).append(" | SDK ").append(Build.VERSION.SDK_INT)
                append(" | ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                append(t.stackTraceToString())
            }
            val f = file(context)
            val old = if (f.exists()) f.readText() else ""
            f.writeText((text + "\n\n" + old).take(MAX))
        }
    }

    fun read(context: Context): String? = file(context).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) { file(context).delete() }

    /** 앱 시작 때 한 번 불러요. 원래 처리기(시스템 종료 화면)는 그대로 이어서 불러요. */
    fun install(context: Context) {
        val app = context.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            write(app, "crash:" + thread.name, e)
            prev?.uncaughtException(thread, e)
        }
    }
}
