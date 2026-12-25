package app.mumchit.core.data

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * 이용자가 앱에서 고른 언어. 고르지 않으면(null) 휴대폰 언어를 따라가요.
 * Android 13부터는 시스템의 앱별 언어에 맡겨서 휴대폰 설정과 늘 같아요.
 * 그 전에는 고른 언어를 기기에 두고, 앱과 액티비티와 서비스의 문구를 그 언어로 바꿔요.
 */
object AppLocale {
    /** 언어 이름은 지금 앱 언어와 상관없이 그 언어로 적어요. 못 읽는 언어로 바뀌어도 다시 찾을 수 있어요. */
    val names = listOf(AppLanguage.KOREAN to "한국어", AppLanguage.ENGLISH to "English", AppLanguage.JAPANESE to "日本語")

    fun nameOf(context: Context): String = names.first { it.first == AppLanguage.of(context) }.second

    private const val FILE = "app_locale"
    private const val KEY = "language"
    private val bySystem = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun chosen(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return saved(context)
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        return if (locales.isEmpty) null else locales[0].language
    }

    /** 고른 언어로 바꾸고 화면을 다시 그려요. null이면 휴대폰 언어로 돌아가요. */
    fun choose(context: Context, language: String?) {
        if (language == chosen(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (language == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language)
            return
        }
        save(context, language)
        applyDefault(context)
        activityOf(context)?.recreate()
    }

    /** 앱이 켜질 때 한 번. Android 12 이하에서 고른 언어는 휴대폰을 13으로 올린 뒤에도 이어져요. */
    fun onAppStart(context: Context) {
        if (!bySystem) return applyDefault(context)
        val old = saved(context) ?: return
        if (chosen(context) == null) choose(context, old)
        save(context, null)
    }

    /** 문구를 쓰지 않고 언어만 보는 코드(조사 고르기)도 같은 언어를 쓰게 해요. */
    fun applyDefault(context: Context) {
        if (bySystem) return
        val phone = (context.applicationContext as ContextWrapper).baseContext.resources.configuration.locales
        LocaleList.setDefault(saved(context)?.let { LocaleList(Locale.forLanguageTag(it)) } ?: phone)
    }

    /** 액티비티의 attachBaseContext에서 덮어쓸 설정. 바꿀 것이 없으면 null이에요. */
    fun configFor(base: Context): Configuration? {
        if (bySystem) return null
        val language = saved(base) ?: return null
        return Configuration().apply {
            fontScale = 0f // 0이면 정하지 않은 값이라 휴대폰의 글자 크기를 그대로 따라가요.
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
    }

    /** 앱과 서비스는 오래 살아 있어요. 문구를 읽을 때마다 지금 고른 언어의 것을 줘요. */
    class LocalizedResources(private val base: Context) {
        private var language: String? = null
        private var cached: Resources? = null

        @Synchronized
        fun get(original: Resources): Resources {
            val config = configFor(base) ?: return original
            val now = config.locales[0].language
            if (cached == null || language != now) {
                cached = base.createConfigurationContext(config).resources
                language = now
            }
            return cached ?: original
        }
    }

    private fun saved(context: Context): String? = prefs(context).getString(KEY, null)

    private fun save(context: Context, language: String?) {
        prefs(context).edit().apply { if (language == null) remove(KEY) else putString(KEY, language) }.apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private tailrec fun activityOf(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> activityOf(context.baseContext)
        else -> null
    }
}
