package app.mumchit.core.data

import android.content.Context
import android.os.Build

/** 지금 설치된 버전. 테스트 기간에는 버전 이름이 그대로라 빌드 번호까지 봐야 업데이트됐는지 알 수 있어요. */
object AppVersion {
    /** "0.1.0 (54)" */
    fun text(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        val build = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        "${info.versionName} ($build)"
    }.getOrDefault("")
}
