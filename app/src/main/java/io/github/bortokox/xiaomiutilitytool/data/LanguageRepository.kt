package io.github.bortokox.xiaomiutilitytool.data

import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import android.app.LocaleConfig
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.os.Build
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** A language the user can pick. [localName] is in the phone's UI language, [nativeName] in itself. */
data class Language(val tag: String, val nativeName: String) {
    val locale: Locale get() = Locale.forLanguageTag(tag)
    val localName: String
        get() = locale.getDisplayName(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }

    companion object {
        val ALL: List<Language> = listOf(
            Language("en-US", "English (US)"),
            Language("en-GB", "English (UK)"),
            Language("pl-PL", "Polski"),
            Language("de-DE", "Deutsch"),
            Language("fr-FR", "Français"),
            Language("es-ES", "Español"),
            Language("it-IT", "Italiano"),
            Language("pt-BR", "Português (Brasil)"),
            Language("pt-PT", "Português (Portugal)"),
            Language("nl-NL", "Nederlands"),
            Language("cs-CZ", "Čeština"),
            Language("sk-SK", "Slovenčina"),
            Language("hu-HU", "Magyar"),
            Language("ro-RO", "Română"),
            Language("uk-UA", "Українська"),
            Language("ru-RU", "Русский"),
            Language("tr-TR", "Türkçe"),
            Language("el-GR", "Ελληνικά"),
            Language("ar", "العربية"),
            Language("hi-IN", "हिन्दी"),
            Language("id-ID", "Bahasa Indonesia"),
            Language("vi-VN", "Tiếng Việt"),
            Language("th-TH", "ไทย"),
            Language("ja-JP", "日本語"),
            Language("ko-KR", "한국어"),
            Language("zh-CN", "简体中文"),
            Language("zh-TW", "繁體中文"),
        )

        /** "en-US,pl" -> "English (US), Polski" */
        fun describe(tags: String): String = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString { t ->
                ALL.firstOrNull { it.tag.equals(t, true) }?.nativeName
                    ?: Locale.forLanguageTag(t).let { it.getDisplayName(it) }.ifBlank { t }
            }
            .ifEmpty { str(R.string.lang_system_default) }
    }
}

/**
 * Per-app language (Android 13+): the same as Settings → Apps → <app> → Language, but
 * applied with `cmd locale` through Shizuku, so it works for any app, even ones whose
 * settings page has no language option. An app can only show languages it ships
 * translations for; otherwise Android falls back to the app's default text.
 */
class LanguageRepository(private val context: Context, private val userId: Int) {

    val supported: Boolean get() = Build.VERSION.SDK_INT >= 33

    private val pm = context.packageManager
    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
    private val tagRe = Regex("^[A-Za-z0-9-]+$")
    private val localesCache = ConcurrentHashMap<String, Optional>()

    /** Wrapper so "unknown" (null) can be cached too. */
    private class Optional(val value: Set<String>?)

    /** pkg -> current language tags ("" = follows the system language). */
    suspend fun load(pkgs: Collection<String>): Map<String, String> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, String>()
        val re = Regex("""Locales for (\S+) for user \d+ are \[(.*)]""")
        pkgs.filter { pkgRe.matches(it) }.chunked(40).forEach { chunk ->
            val script = chunk.joinToString("; ") { "cmd locale get-app-locales $it --user $userId" }
            ShizukuShell.exec(script).output.lineSequence().forEach { line ->
                re.find(line.trim())?.let { m -> result[m.groupValues[1]] = m.groupValues[2].trim() }
            }
        }
        result
    }

    /** Sets [tag] for [pkg]; null resets the app to the system language. */
    suspend fun set(pkg: String, tag: String?): ActionResult {
        val before = if (pkgRe.matches(pkg)) load(listOf(pkg))[pkg] else null
        val r = setRaw(pkg, tag)
        val undo = before?.let { Undo.of(Undo.LANG, "pkg" to pkg, "tag" to it.split(',').first().trim()) }
        return ActivityLog.record(r, undo)
    }

    private suspend fun setRaw(pkg: String, tag: String?): ActionResult {
        val label = if (tag == null) "Reset language" else "Language ${Language.describe(tag)}"
        if (!pkgRe.matches(pkg)) return ActionResult(pkg, label, false, "Invalid package name")
        if (tag != null && !tagRe.matches(tag)) return ActionResult(pkg, label, false, "Invalid language tag")

        // Without --locales the app's list is emptied, i.e. it follows the system language.
        val cmd = "cmd locale set-app-locales $pkg --user $userId" + (tag?.let { " --locales $it" } ?: "")
        val r = ShizukuShell.exec(cmd)
        if (!r.ok || r.output.contains("Unknown package", true) || r.output.contains("Exception", true) ||
            r.output.contains("Error", true)
        ) {
            return ActionResult(pkg, label, false, r.output.ifBlank { "exit ${r.exitCode}" })
        }

        val now = load(listOf(pkg))[pkg]
        val ok = now == null || (tag == null && now.isEmpty()) ||
            (tag != null && now.split(',').any { it.equals(tag, true) })
        val msg = when {
            !ok -> "Android did not apply it (now: ${Language.describe(now.orEmpty())})"
            tag == null -> "Follows system language"
            likelySupports(pkg, tag) == false ->
                "Set, but the app doesn't seem to include ${Language.describe(tag)}, so it will show its default language."
            else -> "Language set to ${Language.describe(tag)}"
        }
        return ActionResult(pkg, label, ok, msg)
    }

    /**
     * Language tags the app ships translations for, or null if that can't be determined.
     * Blocking: call off the main thread.
     */
    fun supportedLanguages(pkg: String): Set<String>? =
        localesCache.getOrPut(pkg) { Optional(computeSupported(pkg)) }.value

    /**
     * Whether [pkg] probably includes [tag]. true = found, false = not found,
     * null = can't tell. Blocking: call off the main thread.
     */
    fun likelySupports(pkg: String, tag: String): Boolean? {
        val set = supportedLanguages(pkg) ?: return null
        val want = Locale.forLanguageTag(tag)
        if (set.any { matches(Locale.forLanguageTag(it), want) }) return true
        // English is usually the default (untagged) text, which isn't listed as a locale.
        if (want.language == "en" && defaultLooksEnglish(pkg) == true) return true
        return false
    }

    private fun matches(have: Locale, want: Locale): Boolean {
        if (have.language != want.language) return false
        if (want.language != "zh") return true
        // Chinese: Simplified (CN/SG/Hans) vs Traditional (TW/HK/MO/Hant) must match.
        fun traditional(l: Locale) = l.script == "Hant" || l.country in setOf("TW", "HK", "MO")
        return traditional(have) == traditional(want)
    }

    private fun appInfo(pkg: String): ApplicationInfo? =
        runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()

    private fun computeSupported(pkg: String): Set<String>? {
        if (!supported) return null
        // 1) The app's declared locale list (res/xml/locales_config), most accurate.
        runCatching {
            val list = LocaleConfig(context.createPackageContext(pkg, 0)).supportedLocales
            if (list != null && !list.isEmpty) return (0 until list.size()).map { list[it].toLanguageTag() }.toSet()
        }
        val ai = appInfo(pkg) ?: return null
        // 2) Locales present in the app's own resources (framework locales excluded).
        runCatching {
            val res = pm.getResourcesForApplication(ai)
            val m = res.assets.javaClass.getMethod("getNonSystemLocales")
            @Suppress("UNCHECKED_CAST")
            val tags = (m.invoke(res.assets) as Array<String>).filter { it.isNotBlank() }.toSet()
            if (tags.isNotEmpty()) return tags
        }
        // 3) Fallback: languages in which the app's label differs from its default label.
        if (ai.labelRes == 0) return null
        val fallback = label(ai, Locale("xx")) ?: return null
        return Language.ALL.filter { l -> label(ai, l.locale)?.let { it != fallback } == true }
            .map { it.tag }.toSet()
    }

    /** True if the app's default (untagged) label isn't the Chinese one, i.e. likely English. */
    private fun defaultLooksEnglish(pkg: String): Boolean? {
        val ai = appInfo(pkg) ?: return null
        if (ai.labelRes == 0) return null
        val def = label(ai, Locale("xx")) ?: return null
        val zh = label(ai, Locale.SIMPLIFIED_CHINESE) ?: return null
        return def != zh || def.all { it.code < 0x2E80 }
    }

    private fun label(ai: ApplicationInfo, l: Locale): String? = if (Build.VERSION.SDK_INT < 31) null else runCatching {
        val cfg = Configuration().apply { setLocale(l) }
        pm.getResourcesForApplication(ai, cfg).getString(ai.labelRes)
    }.getOrNull()
}
