package io.github.bortokox.xiaomiutilitytool.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import io.github.bortokox.xiaomiutilitytool.App
import java.util.Locale

/**
 * Language of this app's own interface, independent of the phone's language.
 * Android 13+: the system per-app language (also in Settings → Apps → Language).
 * Older versions: stored here and applied by wrapping the app's contexts.
 */
object AppLanguage {
    /** "" = follow the phone. Names are shown in their own language. */
    val OPTIONS = listOf("" to null, "en" to "English", "pl" to "Polski")

    private const val PREFS = "app_language"
    private const val KEY = "tag"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Chosen language tag, "" when following the phone. */
    fun current(c: Context): String =
        if (Build.VERSION.SDK_INT >= 33) {
            c.getSystemService(LocaleManager::class.java)?.applicationLocales
                ?.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty()
        } else prefs(c).getString(KEY, "").orEmpty()

    fun set(activity: Activity, tag: String) {
        prefs(activity).edit().putString(KEY, tag).apply()
        if (Build.VERSION.SDK_INT >= 33) {
            // The system saves it and recreates the activity.
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            @Suppress("DEPRECATION")
            App.instance.resources.let { r -> r.updateConfiguration(configFor(r.configuration, tag), r.displayMetrics) }
            activity.recreate()
        }
    }

    /** For attachBaseContext on Android < 13. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = prefs(base).getString(KEY, "").orEmpty()
        if (tag.isEmpty()) return base
        return base.createConfigurationContext(configFor(base.resources.configuration, tag))
    }

    private fun configFor(current: Configuration, tag: String) = Configuration(current).apply {
        if (tag.isEmpty()) setLocales(LocaleList.getDefault()) else setLocale(Locale.forLanguageTag(tag))
    }

    /** Language the interface is shown in right now. */
    fun isPolish(): Boolean = runCatching {
        App.instance.resources.configuration.locales[0].language == "pl"
    }.getOrDefault(false)
}
