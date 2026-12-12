package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import android.content.res.Resources
import android.os.Build
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.shell.SystemLocaleTool
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Regional formats (Android 14+ stores them as Unicode extensions on the locale tag). */
enum class FirstDay(val ext: String?) { AUTO(null), MON("mon"), SUN("sun"), SAT("sat") }
enum class TempUnit(val ext: String?) { AUTO(null), CELSIUS("celsius"), FAHRENHEIT("fahrenhe") }
enum class HourFormat(val value: String?) { AUTO(null), H24("24"), H12("12") }

data class NetworkDefaults(val captivePortal: String?, val ntp: String?) {
    /** True when both point at the global servers this app sets. */
    val global get() = captivePortal == GlobalRepository.CAPTIVE_HTTPS && ntp == GlobalRepository.NTP
}

/**
 * Makes a China ROM behave like a global one: system language (incl. languages the ROM's
 * language list leaves out), notifications for apps that use Google push (FCM), and network
 * services that default to Chinese servers.
 */
class GlobalRepository(private val context: Context, private val power: PowerRepository) {

    // ---------------------------------------------------------------- system language

    /** Current system locales as BCP-47 tags, e.g. "zh-CN" or "pl-PL-u-fw-mon". */
    fun systemLocales(): String = Resources.getSystem().configuration.locales.toLanguageTags()

    fun hourFormat(): HourFormat = runCatching {
        android.provider.Settings.System.getString(context.contentResolver, android.provider.Settings.System.TIME_12_24)
    }.getOrNull().let { v -> HourFormat.entries.firstOrNull { it.value == v } ?: HourFormat.AUTO }

    val regionalFormatsSupported get() = Build.VERSION.SDK_INT >= 34

    fun buildTag(base: String, firstDay: FirstDay, temp: TempUnit): String {
        val ext = buildList {
            if (regionalFormatsSupported) {
                firstDay.ext?.let { add("fw-$it") }
                temp.ext?.let { add("mu-$it") }
            }
        }
        return if (ext.isEmpty()) base else "$base-u-${ext.joinToString("-")}"
    }

    suspend fun setSystemLanguage(tag: String, hour: HourFormat): ActionResult {
        val apk = context.applicationInfo.sourceDir
        val label = str(R.string.gl_lang_action, Locale.forLanguageTag(tag).getDisplayName(Locale.forLanguageTag(tag)))
        val r = ShizukuShell.exec(
            "CLASSPATH='$apk' app_process /system/bin ${SystemLocaleTool::class.java.name} '$tag'"
        )
        val ok = r.ok && r.output.lineSequence().any { it.startsWith("OK ") }
        if (ok) {
            val h = if (hour.value == null) "settings delete system time_12_24" else "settings put system time_12_24 ${hour.value}"
            ShizukuShell.exec(h)
        }
        return ActionResult("android", label, ok, if (ok) str(R.string.gl_lang_done) else r.output.ifBlank { "exit ${r.exitCode}" })
    }

    // ---------------------------------------------------------------- notifications

    /** Installed apps that get their notifications through Google (FCM) and need to stay alive. */
    fun notificationApps(installed: Collection<AppItem>): List<AppItem> {
        val byPkg = installed.filter { it.status == AppStatus.INSTALLED && !it.suspended }.associateBy { it.pkg }
        return PUSH_APPS.mapNotNull { byPkg[it] }
    }

    suspend fun notificationStatus(apps: List<AppItem>): Map<String, Boolean> {
        val m = power.load(apps.map { it.pkg })
        return apps.associate { a ->
            val s = m[a.pkg]
            a.pkg to (s != null && s.whitelisted && s.autostart != false && s.noRestrictions != false)
        }
    }

    suspend fun fixNotifications(apps: List<AppItem>, enable: Boolean, onProgress: (Int, Int) -> Unit): List<ActionResult> {
        val opts = listOf(PowerOption.WHITELIST, PowerOption.AUTOSTART, PowerOption.NO_RESTRICTIONS)
        val out = ArrayList<ActionResult>()
        var done = 0
        apps.forEach { a ->
            opts.forEach { o -> out += power.apply(a.pkg, o, enable).let { it.copy(action = "${a.label}: ${it.action}") } }
            onProgress(++done, apps.size)
        }
        return out
    }

    // ---------------------------------------------------------------- network defaults

    suspend fun networkDefaults(): NetworkDefaults = withContext(Dispatchers.IO) {
        fun get(k: String) = runCatching {
            android.provider.Settings.Global.getString(context.contentResolver, k)
        }.getOrNull()?.takeIf { it.isNotBlank() && it != "null" }
        NetworkDefaults(get("captive_portal_https_url"), get("ntp_server"))
    }

    /** Points the internet check and time sync at Google instead of the ROM's Chinese servers. */
    suspend fun setGlobalNetwork(enable: Boolean): ActionResult {
        val cmd = if (enable) NETWORK_KEYS.joinToString("; ") { (k, v) -> "settings put global $k '$v'" }
        else NETWORK_KEYS.joinToString("; ") { (k, _) -> "settings delete global $k" }
        val r = ShizukuShell.exec(cmd)
        val now = networkDefaults()
        val ok = r.ok && if (enable) now.global else now.captivePortal == null && now.ntp == null
        return ActionResult(
            "network", str(if (enable) R.string.gl_net_apply else R.string.gl_net_restore), ok,
            if (ok) str(R.string.gl_net_done) else r.output.ifBlank { "exit ${r.exitCode}" },
        )
    }

    companion object {
        const val CAPTIVE_HTTPS = "https://www.google.com/generate_204"
        const val NTP = "time.google.com"

        private val NETWORK_KEYS = listOf(
            "captive_portal_https_url" to CAPTIVE_HTTPS,
            "captive_portal_http_url" to "http://connectivitycheck.gstatic.com/generate_204",
            "captive_portal_fallback_url" to "http://www.google.com/gen_204",
            "captive_portal_other_fallback_urls" to "http://play.googleapis.com/generate_204",
            "ntp_server" to NTP,
        )

        /** Google services first: without them no FCM notification arrives at all. */
        val PUSH_APPS = listOf(
            "com.google.android.gms", "com.google.android.gsf", "com.android.vending",
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web",
            "org.thoughtcrime.securesms", "com.facebook.orca", "com.facebook.katana", "com.facebook.lite",
            "com.facebook.mlite", "com.instagram.android", "com.instagram.barcelona", "com.snapchat.android",
            "com.discord", "com.Slack", "com.microsoft.teams", "com.microsoft.office.outlook", "com.skype.raider",
            "com.viber.voip", "jp.naver.line.android", "ch.threema.app", "im.vector.app", "com.twitter.android",
            "com.google.android.gm", "com.google.android.apps.messaging", "com.google.android.apps.dynamite",
            "com.google.android.calendar", "com.google.android.apps.tachyon", "com.google.android.youtube",
            "com.linkedin.android", "com.reddit.frontpage", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        )
    }
}
