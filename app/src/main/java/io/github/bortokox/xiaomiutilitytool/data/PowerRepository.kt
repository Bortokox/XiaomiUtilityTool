package io.github.bortokox.xiaomiutilitytool.data

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.shell.MiuiProcessManager
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Background / battery state of one app. `null` = could not be read on this ROM. */
data class PowerStatus(
    val whitelisted: Boolean = false,
    val autostart: Boolean? = null,
    val background: Boolean? = null,
    val miuiBattery: String? = null,
    val lockedInRecents: Boolean? = null,
) {
    /** MIUI value wins if we can read it; otherwise fall back to the AOSP background op. */
    val noRestrictions: Boolean?
        get() = when {
            miuiBattery != null -> miuiBattery == MIUI_NO_RESTRICT
            else -> background
        }
}

enum class PowerOption(@StringRes private val labelRes: Int, @StringRes private val helpRes: Int) {
    WHITELIST(R.string.power_whitelist, R.string.power_whitelist_help),
    AUTOSTART(R.string.power_autostart, R.string.power_autostart_help),
    NO_RESTRICTIONS(R.string.power_no_restrictions, R.string.power_no_restrictions_help),
    LOCK_RECENTS(R.string.power_lock_recents, R.string.power_lock_recents_help),
    ;

    val label: String get() = str(labelRes)
    val help: String get() = str(helpRes)
}

const val MIUI_NO_RESTRICT = "noRestrict"
private const val MIUI_DEFAULT = "miuiAuto"

/** MIUI's private app-op for Autostart. */
private const val OP_AUTOSTART = "10008"
private const val MIUI_BATTERY_URI = "content://com.miui.powerkeeper.configure/userTable"

class PowerRepository(private val userId: Int) {

    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    /** Whether MIUI PowerKeeper's settings provider could be read through Shizuku. */
    @Volatile var miuiBatteryReadable: Boolean = false
        private set

    suspend fun load(pkgs: Collection<String>): Map<String, PowerStatus> = withContext(Dispatchers.IO) {
        val safe = pkgs.filter { pkgRe.matches(it) }

        val whitelist = ShizukuShell.exec("cmd deviceidle whitelist").output.lineSequence()
            // lines look like "user,com.example,10123" / "system,com.example,1000"
            .mapNotNull { it.split(',').getOrNull(1)?.trim() }
            .toSet()

        val bgIgnored = queryOp("RUN_ANY_IN_BACKGROUND", "ignore") ?: emptySet()
        val autostartAllowed = queryOp(OP_AUTOSTART, "allow")
        val autostart: Map<String, Boolean?> = if (autostartAllowed != null) {
            safe.associateWith { it in autostartAllowed }
        } else {
            // query-op not supported for MIUI op: ask app by app
            perPackageAutostart(safe)
        }
        val miui = loadMiuiBattery()
        val locked = loadLocked()

        safe.associateWith { p ->
            PowerStatus(
                whitelisted = p in whitelist,
                autostart = autostart[p],
                background = p !in bgIgnored,
                miuiBattery = if (miuiBatteryReadable) miui[p] ?: MIUI_DEFAULT else null,
                lockedInRecents = locked?.let { p in it },
            )
        }
    }

    /** Packages whose [op] is in [mode] for this user, or null if the query isn't supported. */
    private suspend fun queryOp(op: String, mode: String): Set<String>? {
        val r = ShizukuShell.exec("cmd appops query-op --user $userId $op $mode")
        if (!r.ok || r.output.contains("Error", true) || r.output.contains("Exception", true) ||
            r.output.contains("Unknown", true)
        ) return null
        return r.output.lineSequence().map { it.trim() }.filter { pkgRe.matches(it) }.toSet()
    }

    private suspend fun perPackageAutostart(pkgs: List<String>): Map<String, Boolean?> {
        val result = mutableMapOf<String, Boolean?>()
        pkgs.chunked(40).forEach { chunk ->
            val script = chunk.joinToString("; ") { p ->
                "echo '@@$p'; cmd appops get --user $userId $p $OP_AUTOSTART 2>&1"
            }
            var current: String? = null
            ShizukuShell.exec(script).output.lineSequence().forEach { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("@@") -> {
                        current = line.removePrefix("@@")
                        result[current!!] = false // default on MIUI: autostart off
                    }
                    current == null -> {}
                    line.contains("Error", true) || line.contains("Unknown", true) -> result[current!!] = null
                    line.contains(OP_AUTOSTART) || line.contains("AUTO_START", true) ->
                        result[current!!] = modeOf(line) == "allow"
                }
            }
        }
        return result
    }

    /** "MIUIOP(10008): allow; time=+1d" -> "allow" */
    private fun modeOf(line: String): String =
        line.substringAfter(':', "").substringBefore(';').trim().lowercase()

    private suspend fun loadMiuiBattery(): Map<String, String> {
        val r = ShizukuShell.exec("content query --uri $MIUI_BATTERY_URI --projection pkgName:bgControl:userId")
        val failed = !r.ok || r.output.contains("Exception", true) || r.output.contains("Error", true) ||
            r.output.contains("Unknown URI", true)
        miuiBatteryReadable = !failed
        if (failed) return emptyMap()
        val map = mutableMapOf<String, String>()
        r.output.lineSequence().filter { it.startsWith("Row:") }.forEach { row ->
            val fields = row.substringAfter(' ').substringAfter(' ') // drop "Row: N"
                .split(", ")
                .mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }
                .toMap()
            val pkg = fields["pkgName"] ?: return@forEach
            val uid = fields["userId"]?.toIntOrNull()
            if (uid == null || uid == userId) fields["bgControl"]?.let { map[pkg] = it }
        }
        return map
    }

    /** Apply or revert one option for one package. */
    suspend fun apply(pkg: String, option: PowerOption, enable: Boolean): ActionResult =
        ActivityLog.record(
            applyRaw(pkg, option, enable),
            Undo.of(Undo.POWER, "pkg" to pkg, "option" to option.name, "enable" to !enable),
        )

    private suspend fun applyRaw(pkg: String, option: PowerOption, enable: Boolean): ActionResult {
        val label = (if (enable) "Enable " else "Disable ") + option.label
        if (!pkgRe.matches(pkg)) return ActionResult(pkg, label, false, "Invalid package name")
        val u = userId
        return when (option) {
            PowerOption.WHITELIST -> {
                val r = ShizukuShell.exec("cmd deviceidle whitelist ${if (enable) "+" else "-"}$pkg")
                val ok = r.ok && !r.output.contains("Error", true) && !r.output.contains("not found", true) &&
                    !r.output.contains("Unknown", true)
                ActionResult(pkg, label, ok, r.output.ifBlank { if (ok) "Success" else "exit ${r.exitCode}" })
            }

            PowerOption.AUTOSTART -> {
                val mode = if (enable) "allow" else "ignore"
                val r = ShizukuShell.exec("cmd appops set --user $u $pkg $OP_AUTOSTART $mode")
                // verify: MIUI may silently refuse
                val check = ShizukuShell.exec("cmd appops get --user $u $pkg $OP_AUTOSTART")
                val now = check.output.lineSequence()
                    .firstOrNull { it.contains(OP_AUTOSTART) || it.contains("AUTO_START", true) }
                    ?.let(::modeOf)
                val ok = r.ok && !r.output.contains("Error", true) && (now == mode || (now == null && !enable))
                val msg = when {
                    ok -> "Autostart ${if (enable) "allowed" else "blocked"}"
                    r.output.isNotBlank() -> r.output
                    else -> "MIUI refused the change. Turn on \"USB debugging (Security settings)\" " +
                        "in Developer options, restart Shizuku and retry."
                }
                ActionResult(pkg, label, ok, msg)
            }

            PowerOption.NO_RESTRICTIONS -> applyNoRestrictions(pkg, enable, label)
            PowerOption.LOCK_RECENTS -> applyLock(pkg, enable, label)
        }
    }

    // ---------------- Lock in Recents ----------------

    /** Locked packages: live from ProcessManager, else from Settings.System "locked_apps". */
    private suspend fun loadLocked(): Set<String>? {
        MiuiProcessManager.lockedApps(userId)?.let { return it }
        return readLockedSetting()?.let { it[userId] ?: emptySet() }
    }

    /** Parses `[{"u":0,"pkgs":["a","b"]}]` into userId -> packages. null = unreadable. */
    private suspend fun readLockedSetting(): Map<Int, Set<String>>? {
        val r = ShizukuShell.exec("settings get system locked_apps")
        if (!r.ok || r.output.contains("Exception", true)) return null
        val text = r.output.trim()
        if (text.isEmpty() || text == "null") return emptyMap()
        return runCatching {
            val arr = JSONArray(text)
            (0 until arr.length()).associate { i ->
                val o = arr.getJSONObject(i)
                val pk = o.optJSONArray("pkgs") ?: JSONArray()
                o.optInt("u", 0) to (0 until pk.length()).map { pk.getString(it) }.toSet()
            }
        }.getOrNull()
    }

    private suspend fun applyLock(pkg: String, enable: Boolean, label: String): ActionResult {
        val err = withContext(Dispatchers.IO) { MiuiProcessManager.setLocked(pkg, userId, enable) }
        if (err == null) {
            val now = withContext(Dispatchers.IO) { MiuiProcessManager.lockedApps(userId) }
            val ok = now == null || (pkg in now) == enable
            return ActionResult(
                pkg, label, ok,
                if (ok) (if (enable) "Locked in Recents" else "Unlocked") else "ProcessManager ignored the change",
            )
        }
        // Fallback: edit the persisted list. ProcessManager reads it at boot.
        val all = readLockedSetting()?.mapValues { it.value.toMutableSet() }?.toMutableMap()
            ?: return ActionResult(pkg, label, false, "Not supported on this ROM ($err)")
        val mine = all.getOrPut(userId) { mutableSetOf() }
        if (enable) mine += pkg else mine -= pkg
        val json = JSONArray().apply {
            all.forEach { (u, pkgs) ->
                put(JSONObject().put("u", u).put("pkgs", JSONArray(pkgs.sorted())))
            }
        }.toString()
        val w = ShizukuShell.exec("settings put system locked_apps '$json'")
        val ok = w.ok && !w.output.contains("Exception", true)
        return ActionResult(
            pkg, label, ok,
            if (ok) "Saved. Takes effect after a reboot (live API unavailable: $err)"
            else "Failed: ${w.output.ifBlank { err }}",
        )
    }

    private suspend fun applyNoRestrictions(pkg: String, enable: Boolean, label: String): ActionResult {
        val u = userId
        val mode = if (enable) "allow" else "default"
        val errors = mutableListOf<String>()

        for (op in listOf("RUN_IN_BACKGROUND", "RUN_ANY_IN_BACKGROUND")) {
            val r = ShizukuShell.exec("cmd appops set --user $u $pkg $op $mode")
            if (!r.ok || r.output.contains("Error", true)) errors += "$op: ${r.output.ifBlank { "exit ${r.exitCode}" }}"
        }
        // Best effort; the system may re-evaluate the bucket later.
        ShizukuShell.exec("am set-standby-bucket --user $u $pkg ${if (enable) "active" else "working_set"}")

        // MIUI battery saver ("No restrictions" / "Battery saver (recommended)")
        val value = if (enable) MIUI_NO_RESTRICT else MIUI_DEFAULT
        val where = "--where \"pkgName='$pkg' AND userId=$u\""
        val existing = ShizukuShell.exec("content query --uri $MIUI_BATTERY_URI --projection bgControl $where")
        val miuiNote: String
        if (!existing.ok || existing.output.contains("Exception", true) || existing.output.contains("Error", true)) {
            miuiNote = "MIUI battery saver isn't accessible on this ROM. Set \"No restrictions\" manually (⚙ button)."
            if (enable) errors += miuiNote
        } else {
            val write = if (existing.output.contains("Row:")) {
                ShizukuShell.exec("content update --uri $MIUI_BATTERY_URI --bind bgControl:s:$value $where")
            } else {
                ShizukuShell.exec(
                    "content insert --uri $MIUI_BATTERY_URI --bind userId:i:$u --bind pkgName:s:$pkg " +
                        "--bind bgControl:s:$value"
                )
            }
            val verify = ShizukuShell.exec("content query --uri $MIUI_BATTERY_URI --projection bgControl $where")
            if (!write.ok || !verify.output.contains("bgControl=$value")) {
                miuiNote = "MIUI battery saver: couldn't change (${write.output.ifBlank { "no effect" }})."
                errors += miuiNote
            } else {
                miuiNote = "MIUI battery saver: $value"
            }
        }

        val ok = errors.isEmpty()
        val msg = if (ok) "Background allowed · $miuiNote".takeIf { enable } ?: "Restored defaults"
        else errors.joinToString("\n")
        return ActionResult(pkg, label, ok, msg)
    }
}
