package app.mumchit.core.data

import android.content.Context
import android.text.format.DateFormat
import kotlinx.datetime.LocalDate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 앱이 지금 보여 주는 언어. 한국어와 일본어가 아니면 모두 영어예요(res/values가 영어예요).
 * 휴대폰 언어가 여러 개면 안드로이드가 앱에 있는 언어를 골라 설정의 맨 앞에 놓아요.
 */
object AppLanguage {
    const val KOREAN = "ko"
    const val JAPANESE = "ja"
    const val ENGLISH = "en"

    fun of(context: Context): String = when (val l = first(context).language) {
        KOREAN, JAPANESE -> l
        else -> ENGLISH
    }

    fun isKorean(context: Context) = of(context) == KOREAN

    fun isJapanese(context: Context) = of(context) == JAPANESE

    /** 오후 4:20, 4:20 PM, 16:20. 휴대폰이 24시간제면 24시간제로 보여줘요. */
    fun time(context: Context, millis: Long): String = format(context, hourSkeleton(context), Date(millis))

    /** 하루의 [minute]번째 분을 시각으로 보여줘요. */
    fun timeOfDay(context: Context, minute: Int): String {
        val c = Calendar.getInstance().apply { clear(); set(2024, 0, 1, minute / 60 % 24, minute % 60) }
        return time(context, c.timeInMillis)
    }

    /** 12월 24일 오후 4:20 */
    fun dateTime(context: Context, millis: Long): String = format(context, "MMMd" + hourSkeleton(context), Date(millis))

    /** [skeleton]에 적은 항목만 그 언어의 순서로 보여줘요. 예: "MMMEd"는 12월 24일 (목), Thu, Dec 24, 12月24日(木) */
    fun date(context: Context, skeleton: String, day: LocalDate): String {
        val c = Calendar.getInstance().apply { clear(); set(day.year, day.month.ordinal, day.day, 12, 0) }
        return format(context, skeleton, c.time)
    }

    fun format(context: Context, skeleton: String, date: Date): String {
        val locale = locale(context)
        return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(date)
    }

    /** 이름 여러 개를 한 줄로 이어요. 일본어는 쉼표 모양이 달라요. */
    fun join(context: Context, items: List<String>): String = items.joinToString(if (of(context) == JAPANESE) "、" else ", ")

    private fun hourSkeleton(context: Context) = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"

    /** 영어 문구 안에 다른 언어의 날짜가 섞이지 않게, 앱에 없는 언어는 영어로 써요. */
    private fun locale(context: Context): Locale =
        first(context).takeIf { it.language == of(context) } ?: Locale.ENGLISH

    private fun first(context: Context): Locale = context.resources.configuration.locales[0]
}
