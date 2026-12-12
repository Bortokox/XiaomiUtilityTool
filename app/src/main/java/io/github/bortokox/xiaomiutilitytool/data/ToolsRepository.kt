package io.github.bortokox.xiaomiutilitytool.data

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.view.Display
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class AppChoice(val pkg: String, val label: String)

/** A default-app role (launcher, browser...) with its current holder and the apps that can take it. */
data class RoleInfo(val role: String, val label: String, val holder: String?, val candidates: List<AppChoice>)

data class KeyboardInfo(val current: String?, val all: List<Pair<String, String>>) // id -> label

data class TweakState(
    val privateDnsMode: String,         // off / opportunistic / hostname
    val privateDnsHost: String,
    val animationScale: Float?,         // null = mixed / unknown
    val densityPhysical: Int?,
    val densityOverride: Int?,
    val peakRefresh: Float?,
    val minRefresh: Float?,
    val supportedRefresh: List<Int>,
)

data class HiddenSetting(@StringRes val titleRes: Int, @StringRes val descRes: Int, val targets: List<String>) {
    val title get() = str(titleRes)
    val description get() = str(descRes)
}

class ToolsRepository(private val context: Context, private val userId: Int) {

    private val pm = context.packageManager
    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    private fun label(pkg: String) = runCatching {
        pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
    }.getOrDefault(pkg)

    @Suppress("DEPRECATION")
    private fun candidates(intent: Intent): List<AppChoice> = runCatching {
        pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.distinct()
            .map { AppChoice(it, label(it)) }.sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

    private fun ok(out: String, exit: Int) = exit == 0 && !out.contains("Error", true) &&
        !out.contains("Exception", true) && !out.contains("Unknown", true)

    // ---------------- Default apps ----------------

    suspend fun roles(): List<RoleInfo> = withContext(Dispatchers.IO) {
        listOf(
            Triple("android.app.role.HOME", str(R.string.role_launcher),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)),
            Triple("android.app.role.BROWSER", str(R.string.role_browser),
                Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)),
            Triple("android.app.role.SMS", str(R.string.role_sms),
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))),
            Triple("android.app.role.DIALER", str(R.string.role_phone),
                Intent(Intent.ACTION_DIAL)),
        ).map { (role, name, intent) ->
            val r = ShizukuShell.exec("cmd role get-role-holders --user $userId $role")
            val holder = r.output.split(';', ',', '\n', ' ').map { it.trim() }.firstOrNull { pkgRe.matches(it) }
            RoleInfo(role, name, holder, candidates(intent))
        }
    }

    suspend fun setRole(role: String, pkg: String): ActionResult {
        val r = ShizukuShell.exec("cmd role add-role-holder --user $userId $role $pkg")
        val check = ShizukuShell.exec("cmd role get-role-holders --user $userId $role").output
        val done = ok(r.output, r.exitCode) && pkg in check
        return ActionResult(pkg, "Default ${role.substringAfterLast('.').lowercase()}", done,
            if (done) "Set as default" else r.output.ifBlank { "The system refused the change" })
    }

    suspend fun keyboards(): KeyboardInfo = withContext(Dispatchers.IO) {
        val all = ShizukuShell.exec("ime list -a -s").output.lineSequence().map { it.trim() }
            .filter { it.contains('/') }.toList()
        val current = ShizukuShell.exec("settings get secure default_input_method").output.trim()
            .takeIf { it.contains('/') }
        KeyboardInfo(current, all.map { it to label(it.substringBefore('/')) })
    }

    suspend fun setKeyboard(id: String): ActionResult {
        if (!Regex("^[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+$").matches(id)) return ActionResult(id, "Keyboard", false, "Invalid id")
        ShizukuShell.exec("ime enable '$id'")
        val r = ShizukuShell.exec("ime set '$id'")
        return ActionResult(id.substringBefore('/'), "Default keyboard", ok(r.output, r.exitCode),
            r.output.ifBlank { "Done" })
    }

    // ---------------- Tweaks ----------------

    suspend fun tweaks(): TweakState = withContext(Dispatchers.IO) {
        suspend fun get(ns: String, key: String) =
            ShizukuShell.exec("settings get $ns $key").output.trim().takeIf { it.isNotEmpty() && it != "null" }

        val scales = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
            .map { get("global", it)?.toFloatOrNull() ?: 1f }.distinct()
        val wm = ShizukuShell.exec("wm density").output
        val phys = Regex("Physical density: (\\d+)").find(wm)?.groupValues?.get(1)?.toIntOrNull()
        val over = Regex("Override density: (\\d+)").find(wm)?.groupValues?.get(1)?.toIntOrNull()
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val rates = display?.supportedModes?.map { it.refreshRate.roundToInt() }?.distinct()?.sorted().orEmpty()
        TweakState(
            privateDnsMode = get("global", "private_dns_mode") ?: "off",
            privateDnsHost = get("global", "private_dns_specifier").orEmpty(),
            animationScale = scales.singleOrNull(),
            densityPhysical = phys,
            densityOverride = over,
            peakRefresh = get("system", "peak_refresh_rate")?.toFloatOrNull(),
            minRefresh = get("system", "min_refresh_rate")?.toFloatOrNull(),
            supportedRefresh = rates,
        )
    }

    /** host == null: off; "" : automatic; otherwise that hostname. */
    suspend fun setPrivateDns(host: String?): ActionResult {
        val cmd = when {
            host == null -> "settings put global private_dns_mode off"
            host.isEmpty() -> "settings put global private_dns_mode opportunistic"
            Regex("^[A-Za-z0-9.-]+$").matches(host) ->
                "settings put global private_dns_specifier $host && settings put global private_dns_mode hostname"
            else -> return ActionResult("dns", "Private DNS", false, "Invalid hostname")
        }
        val r = ShizukuShell.exec(cmd)
        val what = when (host) {
            null -> "off"
            "" -> "automatic"
            else -> host
        }
        return ActionResult("Private DNS", "Private DNS $what", ok(r.output, r.exitCode), r.output.ifBlank { "Done" })
    }

    suspend fun setAnimationScale(scale: Float): ActionResult {
        val v = scale.toString()
        val r = ShizukuShell.exec(
            "settings put global window_animation_scale $v && settings put global transition_animation_scale $v && " +
                "settings put global animator_duration_scale $v"
        )
        return ActionResult("Animations", "Animation speed ${v}x", ok(r.output, r.exitCode), r.output.ifBlank { "Done" })
    }

    /** dpi == null resets to the physical density. */
    suspend fun setDensity(dpi: Int?): ActionResult {
        if (dpi != null && dpi !in 200..800) return ActionResult("Density", "Screen density", false, "Out of range")
        val r = ShizukuShell.exec(if (dpi == null) "wm density reset" else "wm density $dpi")
        return ActionResult("Density", "Screen density ${dpi ?: "reset"}", ok(r.output, r.exitCode), r.output.ifBlank { "Done" })
    }

    /** hz == null restores the system default. */
    suspend fun setRefreshRate(hz: Int?): ActionResult {
        val r = ShizukuShell.exec(
            if (hz == null) "settings delete system min_refresh_rate; settings delete system peak_refresh_rate"
            else "settings put system peak_refresh_rate $hz.0 && settings put system min_refresh_rate $hz.0"
        )
        return ActionResult("Refresh rate", "Refresh rate ${hz?.let { "$it Hz" } ?: "default"}",
            ok(r.output, r.exitCode), r.output.ifBlank { "Done" })
    }

    // ---------------- Hidden settings ----------------

    /** Opens the first target that works. Targets are `am start` arguments. */
    suspend fun open(setting: HiddenSetting): ActionResult {
        var last = ""
        for (t in setting.targets) {
            val r = ShizukuShell.exec("am start --user $userId $t")
            if (ok(r.output, r.exitCode) && !r.output.contains("does not exist", true)) {
                return ActionResult(setting.title, "Open", true, "Opened")
            }
            last = r.output
        }
        return ActionResult(setting.title, "Open", false, "Not available on this ROM. $last".trim())
    }

    companion object {
        val GOOGLE_PACKAGES get() = listOf(
            "com.google.android.gms" to str(R.string.google_gms),
            "com.google.android.gsf" to str(R.string.google_gsf),
            "com.android.vending" to str(R.string.google_vending),
        )

        val DNS_PRESETS get() = listOf(
            "dns.adguard-dns.com" to str(R.string.dns_adguard),
            "family.adguard-dns.com" to "AdGuard Family",
            "one.one.one.one" to "Cloudflare",
            "dns.google" to "Google",
            "dns.quad9.net" to str(R.string.dns_quad9),
        )

        val HIDDEN = listOf(
            HiddenSetting(R.string.hs_autostart, R.string.hs_autostart_d,
                listOf("-n com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity")),
            HiddenSetting(R.string.hs_perm, R.string.hs_perm_d,
                listOf("-n com.miui.securitycenter/com.miui.permcenter.MainAcitivty",
                    "-a miui.intent.action.APP_PERM_EDITOR")),
            HiddenSetting(R.string.hs_battery, R.string.hs_battery_d,
                listOf("-a android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS")),
            HiddenSetting(R.string.hs_notif, R.string.hs_notif_d,
                listOf("-a android.settings.NOTIFICATION_HISTORY",
                    "-n com.android.settings/.notification.history.NotificationHistoryActivity")),
            HiddenSetting(R.string.hs_default, R.string.hs_default_d,
                listOf("-a android.settings.MANAGE_DEFAULT_APPS_SETTINGS")),
            HiddenSetting(R.string.hs_all, R.string.hs_all_d,
                listOf("-a android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS")),
            HiddenSetting(R.string.hs_usage, R.string.hs_usage_d,
                listOf("-a android.settings.USAGE_ACCESS_SETTINGS")),
            HiddenSetting(R.string.hs_dev, R.string.hs_dev_d,
                listOf("-a android.settings.APPLICATION_DEVELOPMENT_SETTINGS")),
            HiddenSetting(R.string.hs_radio, R.string.hs_radio_d,
                listOf("-n com.android.phone/.settings.RadioInfo", "-n com.android.settings/.RadioInfo")),
        )
    }
}
