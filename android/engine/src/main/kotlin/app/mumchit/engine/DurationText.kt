package app.mumchit.engine

import android.content.Context

/** 분을 "45분", "1시간", "1시간 20분"처럼 써요. */
fun Context.durationText(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> getString(R.string.duration_m, m)
        m == 0 -> getString(R.string.duration_h, h)
        else -> getString(R.string.duration_hm, h, m)
    }
}
