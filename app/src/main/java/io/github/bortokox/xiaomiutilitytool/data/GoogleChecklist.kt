package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class CheckState { OK, WARN, FAIL }

/** How a failed check is fixed: by this app, or by the user in a settings screen. */
enum class FixKind { AUTO, OPEN_SETTINGS, NONE }

enum class CheckId(@StringRes val titleRes: Int, val fix: FixKind) {
    SERVICES(R.string.gc_services, FixKind.AUTO),
    PLAY_STORE(R.string.gc_play_store, FixKind.AUTO),
    ACCOUNT(R.string.gc_account, FixKind.OPEN_SETTINGS),
    BACKGROUND(R.string.gc_background, FixKind.AUTO),
    PERMISSIONS(R.string.gc_permissions, FixKind.AUTO),
    LOCATION(R.string.gc_location, FixKind.OPEN_SETTINGS),
    BACKUP(R.string.gc_backup, FixKind.AUTO),
    NETWORK(R.string.gc_network, FixKind.AUTO),
}

data class CheckItem(val id: CheckId, val state: CheckState, val detail: String, val fixable: Boolean)

/**
 * Checks what Google services need to work on a China ROM and fixes what can be fixed
 * through Shizuku. Account and location need the user's own action in Settings.
 */
class GoogleChecklist(
    private val context: Context,
    private val apps: AppRepository,
    private val power: PowerRepository,
    private val global: GlobalRepository,
) {
    private val pm = context.packageManager

    private fun versionOf(pkg: String): String? = runCatching {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES).versionName
    }.getOrNull()

    /** Runtime permissions [pkg] requests from [GMS_PERMISSIONS] that aren't granted. */
    private fun missingPermissions(pkg: String): List<String> {
        val requested = runCatching {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet()
        }.getOrNull() ?: return emptyList()
        return GMS_PERMISSIONS.filter { it in requested && pm.checkPermission(it, pkg) != PackageManager.PERMISSION_GRANTED }
    }

    private fun packageCheck(id: CheckId, pkgs: List<String>, byPkg: Map<String, AppItem>): CheckItem {
        val missing = pkgs.filter { byPkg[it] == null }
        val off = pkgs.mapNotNull { byPkg[it] }.filter { it.status != AppStatus.INSTALLED || it.suspended }
        return when {
            missing.isNotEmpty() -> CheckItem(id, CheckState.FAIL, str(R.string.gc_not_in_rom, missing.joinToString()), false)
            off.isNotEmpty() -> CheckItem(id, CheckState.FAIL, str(R.string.gc_turned_off, off.joinToString { it.label }), true)
            else -> CheckItem(id, CheckState.OK, str(R.string.gc_version, versionOf(pkgs.first()) ?: "?"), false)
        }
    }

    suspend fun run(installed: List<AppItem>): List<CheckItem> = withContext(Dispatchers.IO) {
        val byPkg = installed.associateBy { it.pkg }
        val out = ArrayList<CheckItem>()
        out += packageCheck(CheckId.SERVICES, listOf(GMS, GSF), byPkg)
        out += packageCheck(CheckId.PLAY_STORE, listOf(VENDING), byPkg)

        // dumpsys repeats each account in several sections: count distinct names (never shown)
        val dump = ShizukuShell.exec("dumpsys account").output
        val names = Regex("name=([^,}]+), type=com\\.google\\b").findAll(dump).map { it.groupValues[1] }.toSet().size
        val n = if (names > 0) names else if (dump.contains("type=com.google")) 1 else 0
        out += if (n > 0) CheckItem(CheckId.ACCOUNT, CheckState.OK, str(R.string.gc_accounts, n), false)
        else CheckItem(CheckId.ACCOUNT, CheckState.FAIL, str(R.string.gc_no_account), true)

        val present = POWER_PKGS.filter { byPkg[it]?.status == AppStatus.INSTALLED }
        val st = if (present.isEmpty()) emptyMap() else power.load(present)
        val restricted = present.filter { p ->
            val s = st[p]
            s == null || !s.whitelisted || s.autostart == false || s.noRestrictions == false
        }
        out += if (restricted.isEmpty()) CheckItem(CheckId.BACKGROUND, CheckState.OK, str(R.string.gc_background_ok), false)
        else CheckItem(CheckId.BACKGROUND, CheckState.FAIL,
            str(R.string.gc_background_bad, restricted.map { byPkg[it]?.label ?: it }.joinToString()), true)

        val perms = listOf(GMS, VENDING).filter { byPkg[it]?.status == AppStatus.INSTALLED }
            .associateWith { missingPermissions(it) }.filterValues { it.isNotEmpty() }
        out += if (perms.isEmpty()) CheckItem(CheckId.PERMISSIONS, CheckState.OK, str(R.string.gc_permissions_ok), false)
        else CheckItem(CheckId.PERMISSIONS, CheckState.WARN, str(R.string.gc_permissions_bad,
            perms.values.flatten().distinct().joinToString { it.substringAfterLast('.') }), true)

        val locOn = Build.VERSION.SDK_INT < 28 ||
            context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
        out += if (locOn) CheckItem(CheckId.LOCATION, CheckState.OK, str(R.string.gc_location_ok), false)
        else CheckItem(CheckId.LOCATION, CheckState.WARN, str(R.string.gc_location_off), true)

        out += backupCheck()

        val net = global.networkDefaults()
        out += if (net.global) CheckItem(CheckId.NETWORK, CheckState.OK, str(R.string.gc_network_ok), false)
        else CheckItem(CheckId.NETWORK, CheckState.WARN, str(R.string.gc_network_bad), true)
        out
    }

    private suspend fun backupCheck(): CheckItem {
        val state = ShizukuShell.exec("bmgr enabled").output
        val enabled = state.contains("enabled", true) && !state.contains("disabled", true)
        val transports = ShizukuShell.exec("bmgr list transports").output.lines()
        val current = transports.firstOrNull { it.trim().startsWith("*") }?.trim()?.removePrefix("*")?.trim()
        val google = transports.map { it.trim().removePrefix("*").trim() }.firstOrNull { it.startsWith(GMS) }
        return when {
            google == null -> CheckItem(CheckId.BACKUP, CheckState.WARN, str(R.string.gc_backup_unavailable), false)
            enabled && current == google -> CheckItem(CheckId.BACKUP, CheckState.OK, str(R.string.gc_backup_ok), false)
            else -> CheckItem(CheckId.BACKUP, CheckState.WARN,
                str(R.string.gc_backup_bad, if (enabled) current ?: "?" else str(R.string.off)), true)
        }
    }

    /** Fixes one automatic check. */
    suspend fun fix(id: CheckId, installed: List<AppItem>): List<ActionResult> {
        val byPkg = installed.associateBy { it.pkg }
        return when (id) {
            CheckId.SERVICES, CheckId.PLAY_STORE -> (if (id == CheckId.SERVICES) listOf(GMS, GSF) else listOf(VENDING))
                .mapNotNull { byPkg[it] }.filter { it.status != AppStatus.INSTALLED || it.suspended }
                .map { apps.apply(it, Action.RESTORE) }
            CheckId.BACKGROUND -> POWER_PKGS.filter { byPkg[it]?.status == AppStatus.INSTALLED }.flatMap { p ->
                listOf(PowerOption.WHITELIST, PowerOption.AUTOSTART, PowerOption.NO_RESTRICTIONS).map { o ->
                    power.apply(p, o, true).let { it.copy(action = "${byPkg[p]?.label ?: p}: ${it.action}") }
                }
            }
            CheckId.PERMISSIONS -> listOf(GMS, VENDING).filter { byPkg[it]?.status == AppStatus.INSTALLED }.flatMap { p ->
                missingPermissions(p).map { perm ->
                    val r = ShizukuShell.exec("pm grant --user ${apps.userId} $p $perm")
                    val ok = r.ok && !r.output.contains("Exception", true)
                    ActivityLog.record(ActionResult(p, str(R.string.gc_grant, byPkg[p]?.label ?: p, perm.substringAfterLast('.')), ok,
                        r.output.ifBlank { if (ok) "Granted" else "exit ${r.exitCode}" }))
                }
            }
            CheckId.BACKUP -> {
                val google = ShizukuShell.exec("bmgr list transports").output.lines()
                    .map { it.trim().removePrefix("*").trim() }.firstOrNull { it.startsWith(GMS) }
                if (google == null) emptyList()
                else {
                    val r = ShizukuShell.exec("bmgr enable true; bmgr transport '$google'")
                    val ok = r.ok && !r.output.contains("Error", true) && !r.output.contains("Exception", true)
                    listOf(ActivityLog.record(ActionResult("backup", str(R.string.gc_backup), ok, r.output.ifBlank { "Done" })))
                }
            }
            CheckId.NETWORK -> listOf(global.setGlobalNetwork(true))
            CheckId.ACCOUNT, CheckId.LOCATION -> emptyList()
        }
    }

    companion object {
        const val GMS = "com.google.android.gms"
        const val GSF = "com.google.android.gsf"
        const val VENDING = "com.android.vending"
        private val POWER_PKGS = listOf(GMS, GSF, VENDING)

        /** Grant order matters: background location needs fine location first. */
        private val GMS_PERMISSIONS = listOf(
            "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION", "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS", "android.permission.GET_ACCOUNTS", "android.permission.READ_PHONE_STATE",
            "android.permission.POST_NOTIFICATIONS", "android.permission.BLUETOOTH_SCAN",
            "android.permission.BLUETOOTH_CONNECT", "android.permission.NEARBY_WIFI_DEVICES",
        )
    }
}
