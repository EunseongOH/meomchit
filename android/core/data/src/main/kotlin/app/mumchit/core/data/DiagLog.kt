package app.mumchit.core.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 멈칫이 언제 무엇을 판단했는지 최근 기록을 기기 안에만 남겨요(테스트 기간 진단용).
 * 제한한 앱의 패키지 이름, 시각, 판정 이유만 담아요. 화면 내용은 담지 않아요.
 */
object DiagLog {
    private const val NAME = "diag.txt"
    private const val MAX_LINES = 80
    private val lock = Any()
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    private fun file(context: Context) = File(context.applicationContext.filesDir, NAME)

    fun add(context: Context, line: String) {
        runCatching {
            synchronized(lock) {
                val f = file(context)
                val old = if (f.exists()) f.readLines() else emptyList()
                val next = (old + (fmt.format(Date()) + " " + line)).takeLast(MAX_LINES)
                f.writeText(next.joinToString("\n"))
            }
        }
    }

    fun read(context: Context): String = runCatching { file(context).takeIf { it.exists() }?.readText() }.getOrNull().orEmpty()

    /** 오류 기록과 판정 기록을 한 번에 복사할 수 있게 묶어요. */
    fun report(context: Context): String = buildString {
        append("[버전] ").append(AppVersion.text(context)).append("\n\n")
        append("[판정 기록]\n").append(read(context).ifBlank { "(없음)" })
        CrashLog.read(context)?.let { append("\n\n[오류 기록]\n").append(it) }
    }
}
