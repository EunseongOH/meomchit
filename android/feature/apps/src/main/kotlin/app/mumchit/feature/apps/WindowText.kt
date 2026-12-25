package app.mumchit.feature.apps

import android.content.Context
import app.mumchit.core.data.AppLanguage
import app.mumchit.core.model.TimeWindow

/** 시간대 표시 문구. "평일 오후 10:00 ~ 오전 7:00" */
object WindowText {
    fun days(context: Context, days: Int): String = when (days) {
        TimeWindow.EVERY_DAY -> context.getString(R.string.days_every)
        TimeWindow.WEEKDAYS -> context.getString(R.string.days_weekdays)
        TimeWindow.WEEKEND -> context.getString(R.string.days_weekend)
        else -> dayList(context, days)
    }

    fun dayList(context: Context, days: Int): String {
        val names = context.resources.getStringArray(R.array.day_names)
        return (1..7).filter { days and (1 shl (it - 1)) != 0 }.joinToString(" ") { names[it - 1] }
    }

    fun time(context: Context, minute: Int): String = AppLanguage.timeOfDay(context, minute)

    fun title(context: Context, w: TimeWindow): String =
        if (w.allDay) context.getString(R.string.window_all_day, days(context, w.days))
        else context.getString(R.string.window_range, days(context, w.days), time(context, w.startMin), time(context, w.endMin))

    fun detail(context: Context, w: TimeWindow): String {
        val list = dayList(context, w.days)
        return if (w.overnight) context.getString(R.string.window_overnight, list) else list
    }
}
