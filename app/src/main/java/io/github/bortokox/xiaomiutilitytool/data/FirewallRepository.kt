package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell

/**
 * Per-app internet blocking without VPN or root, using the connectivity service's
 * firewall chain (same approach as ShizuWall):
 *   cmd connectivity set-chain3-enabled true
 *   cmd connectivity set-package-networking-enabled false <pkg>
 *
 * Android forgets these rules on reboot and offers no way to read them back, so the
 * blocked list is stored here and re-applied by [reapply] when Shizuku connects.
 */
class FirewallRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("firewall", Context.MODE_PRIVATE)
    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    var blocked: Set<String>
        get() = prefs.getStringSet(KEY, emptySet()).orEmpty().toSet()
        private set(value) {
            prefs.edit().putStringSet(KEY, value).apply()
        }

    /** Returns null on success or an error message. */
    private suspend fun enableChain(): String? {
        val r = ShizukuShell.exec("cmd connectivity set-chain3-enabled true")
        return if (r.ok && !r.output.contains("Unknown", true) && !r.output.contains("Error", true) &&
            !r.output.contains("Exception", true)
        ) null else r.output.ifBlank { "exit ${r.exitCode}" }
    }

    private suspend fun setNetworking(pkg: String, enabled: Boolean): String? {
        val r = ShizukuShell.exec("cmd connectivity set-package-networking-enabled $enabled $pkg")
        return if (r.ok && !r.output.contains("Unknown", true) && !r.output.contains("Error", true) &&
            !r.output.contains("Exception", true)
        ) null else r.output.ifBlank { "exit ${r.exitCode}" }
    }

    suspend fun setBlocked(pkg: String, block: Boolean): ActionResult =
        ActivityLog.record(setBlockedRaw(pkg, block), Undo.of(Undo.FIREWALL, "pkg" to pkg, "block" to !block))

    private suspend fun setBlockedRaw(pkg: String, block: Boolean): ActionResult {
        val label = if (block) "Block internet" else "Allow internet"
        if (!pkgRe.matches(pkg)) return ActionResult(pkg, label, false, "Invalid package name")
        if (block) sharedUidProblem(pkg)?.let { return ActionResult(pkg, label, false, it) }
        if (block) enableChain()?.let { return ActionResult(pkg, label, false, unsupported(it)) }
        setNetworking(pkg, !block)?.let { return ActionResult(pkg, label, false, unsupported(it)) }
        blocked = if (block) blocked + pkg else blocked - pkg
        return ActionResult(
            pkg, label, true,
            if (block) "Blocked (re-applied automatically after reboot when you open the app)" else "Allowed",
        )
    }

    /** Re-applies stored blocks (they're lost on reboot). Returns how many failed. */
    suspend fun reapply(): Int {
        val list = blocked
        if (list.isEmpty()) return 0
        if (enableChain() != null) return list.size
        return list.count { pkg -> pkgRe.matches(pkg) && setNetworking(pkg, false) != null }
    }

    /**
     * The firewall works per UID. System packages that share a UID (android.uid.system,
     * android.uid.phone, ...) would take every other package with that UID offline, so they
     * are refused. Returns null if [pkg] is safe to block.
     */
    fun sharedUidProblem(pkg: String): String? {
        val pm = context.packageManager
        val uid = runCatching {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES).uid
        }.getOrNull() ?: return null // unknown here: let the system decide
        if (android.os.Process.isApplicationUid(uid).not()) {
            return "Core system component (UID $uid): blocking it would cut off the system."
        }
        val others = pm.getPackagesForUid(uid).orEmpty().filter { it != pkg }
        return if (others.isEmpty()) null
        else "Shares its network identity with ${others.size} other package(s) (${others.take(3).joinToString()}); blocking it would cut them off too."
    }

    private fun unsupported(out: String) =
        if (out.contains("Unknown", true)) "$out\nThis Android version doesn't support per-app network blocking." else out

    private companion object {
        const val KEY = "blocked"
    }
}
