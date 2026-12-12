package io.github.bortokox.xiaomiutilitytool.data

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import io.github.bortokox.xiaomiutilitytool.shell.ShellProtocol
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AppStatus { INSTALLED, DISABLED, REMOVED }

data class AppItem(
    val pkg: String,
    val label: String,
    val isSystem: Boolean,
    val status: AppStatus,
    val bloat: BloatEntry?,
    /** Frozen with `pm suspend`: still installed, but greyed out and can't run. */
    val suspended: Boolean = false,
) {
    val isProtected get() = pkg in BloatList.protected
}

enum class Action(@StringRes private val verbRes: Int) {
    REMOVE(R.string.action_remove), DISABLE(R.string.action_disable), RESTORE(R.string.action_restore),
    FREEZE(R.string.action_freeze), UNFREEZE(R.string.action_unfreeze),
    ;

    val verb: String get() = str(verbRes)
}

data class ActionResult(val pkg: String, val action: String, val ok: Boolean, val message: String)

class AppRepository(private val context: Context) {

    /** Android user the app runs as (0 = owner; Second Space / work profile differ). */
    val userId: Int = android.os.Process.myUid() / 100_000

    private val pm = context.packageManager

    private suspend fun listPackages(flags: String): Set<String> {
        val r = ShizukuShell.exec("pm list packages $flags --user $userId")
        if (!r.ok) error("pm list packages failed: ${r.output}")
        return r.output.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    suspend fun loadApps(): List<AppItem> = withContext(Dispatchers.IO) {
        // -u : include packages uninstalled for this user (still on /system)
        val all = listPackages("-u")
        val installed = listPackages("")
        val disabled = listPackages("-d")

        all.map { pkg ->
            val status = when {
                pkg !in installed -> AppStatus.REMOVED
                pkg in disabled -> AppStatus.DISABLED
                else -> AppStatus.INSTALLED
            }
            val info = appInfo(pkg)
            AppItem(
                pkg = pkg,
                label = info?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() && it != pkg }
                    ?: BloatList.byPackage[pkg]?.name ?: pkg,
                isSystem = info == null || (info.flags and
                    (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0,
                status = status,
                bloat = BloatList.byPackage[pkg],
                suspended = info != null && (info.flags and ApplicationInfo.FLAG_SUSPENDED) != 0,
            )
        }.sortedWith(compareBy({ it.label.lowercase() }, { it.pkg }))
    }

    @Suppress("DEPRECATION")
    private fun appInfo(pkg: String): ApplicationInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(
                pkg, PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong())
            )
        } else {
            pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
        }
    }.getOrNull()

    suspend fun apply(item: AppItem, action: Action): ActionResult {
        val r = applyRaw(item, action)
        val undo = when (action) {
            Action.REMOVE, Action.DISABLE, Action.FREEZE -> Undo.of(Undo.APP_RESTORE, "pkg" to item.pkg)
            Action.UNFREEZE -> Undo.of(Undo.APP_ACTION, "pkg" to item.pkg, "action" to Action.FREEZE.name)
            Action.RESTORE -> when {
                item.status == AppStatus.REMOVED -> Action.REMOVE
                item.status == AppStatus.DISABLED -> Action.DISABLE
                item.suspended -> Action.FREEZE
                else -> null
            }?.let { Undo.of(Undo.APP_ACTION, "pkg" to item.pkg, "action" to it.name) }
        }
        return ActivityLog.record(r, undo)
    }

    /** Brings [pkg] back whatever happened to it: reinstall for this user, enable, unfreeze. */
    suspend fun restoreAny(pkg: String): ActionResult {
        val label = Action.RESTORE.verb
        if (!Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$").matches(pkg)) return ActionResult(pkg, label, false, "Invalid package name")
        val u = userId
        val r = ShizukuShell.exec(
            "cmd package install-existing --user $u $pkg; pm enable --user $u $pkg; pm unsuspend --user $u $pkg"
        )
        val installed = ShizukuShell.exec("pm list packages --user $u $pkg").output
            .lineSequence().any { it.trim() == "package:$pkg" }
        return ActivityLog.record(ActionResult(pkg, label, installed, if (installed) "Success" else r.output.ifBlank { "exit ${r.exitCode}" }))
    }

    private suspend fun applyRaw(item: AppItem, action: Action): ActionResult {
        if (item.isProtected) {
            return ActionResult(item.pkg, action.verb, false, "Protected package, skipped")
        }
        val pkg = item.pkg
        val u = userId
        val r: ShellProtocol.Result = when (action) {
            // -k keeps data/cache so a restore brings the app back as it was.
            Action.REMOVE -> ShizukuShell.exec("pm uninstall -k --user $u $pkg")
            Action.DISABLE -> ShizukuShell.exec("pm disable-user --user $u $pkg")
            Action.FREEZE -> ShizukuShell.exec("pm suspend --user $u $pkg")
            Action.UNFREEZE -> ShizukuShell.exec("pm unsuspend --user $u $pkg")
            Action.RESTORE -> when {
                item.status == AppStatus.REMOVED -> ShizukuShell.exec("cmd package install-existing --user $u $pkg")
                item.status == AppStatus.DISABLED -> ShizukuShell.exec("pm enable --user $u $pkg")
                item.suspended -> ShizukuShell.exec("pm unsuspend --user $u $pkg")
                else -> ShellProtocol.Result(0, "Already installed")
            }
        }
        val out = r.output.ifBlank { if (r.ok) "Success" else "exit ${r.exitCode}" }
        // pm often exits 0 but prints "Failure [...]"
        val ok = r.ok && !out.contains("Failure", true) && !out.contains("Exception", true) &&
            !out.contains("Error", true)
        return ActionResult(pkg, action.verb, ok, out.lines().firstOrNull { it.isNotBlank() } ?: out)
    }

    /** ADB commands equivalent to the given removals, for safekeeping / recovery. */
    fun restoreScript(pkgs: Collection<String>): String = buildString {
        appendLine("# Xiaomi Utility Tool restore script: run with a PC: adb shell < this_file")
        pkgs.sorted().forEach {
            appendLine("cmd package install-existing --user $userId $it")
            appendLine("pm enable --user $userId $it")
            appendLine("pm unsuspend --user $userId $it")
        }
    }
}
