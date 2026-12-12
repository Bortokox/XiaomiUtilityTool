package io.github.bortokox.xiaomiutilitytool.data

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A permission group as users know it. Runtime groups map to Android permissions
 * (pm grant / pm revoke); [appOp] groups are app-ops (cmd appops set).
 */
enum class PermGroup(
    @StringRes private val labelRes: Int,
    val permissions: List<String> = emptyList(),
    val appOp: String? = null,
    /** Shown in the "deny sensitive" preset. */
    val sensitive: Boolean = true,
    val miui: Boolean = false,
    /** Internet access, handled by the firewall instead of pm/appops. */
    val firewall: Boolean = false,
) {
    LOCATION(R.string.perm_location, listOf(
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
    )),
    CAMERA(R.string.perm_camera, listOf("android.permission.CAMERA")),
    MICROPHONE(R.string.perm_microphone, listOf("android.permission.RECORD_AUDIO")),
    CONTACTS(R.string.perm_contacts, listOf(
        "android.permission.READ_CONTACTS",
        "android.permission.WRITE_CONTACTS",
        "android.permission.GET_ACCOUNTS",
    )),
    PHONE(R.string.perm_phone, listOf(
        "android.permission.READ_PHONE_STATE",
        "android.permission.READ_PHONE_NUMBERS",
        "android.permission.CALL_PHONE",
        "android.permission.ANSWER_PHONE_CALLS",
        "android.permission.ADD_VOICEMAIL",
        "android.permission.USE_SIP",
    )),
    CALL_LOG(R.string.perm_call_log, listOf(
        "android.permission.READ_CALL_LOG",
        "android.permission.WRITE_CALL_LOG",
        "android.permission.PROCESS_OUTGOING_CALLS",
    )),
    SMS(R.string.perm_sms, listOf(
        "android.permission.SEND_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.READ_SMS",
        "android.permission.RECEIVE_WAP_PUSH",
        "android.permission.RECEIVE_MMS",
    )),
    CALENDAR(R.string.perm_calendar, listOf(
        "android.permission.READ_CALENDAR",
        "android.permission.WRITE_CALENDAR",
    )),
    STORAGE(R.string.perm_storage, listOf(
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_AUDIO",
        "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
    )),
    NEARBY(R.string.perm_nearby, listOf(
        "android.permission.BLUETOOTH_SCAN",
        "android.permission.BLUETOOTH_CONNECT",
        "android.permission.BLUETOOTH_ADVERTISE",
        "android.permission.NEARBY_WIFI_DEVICES",
        "android.permission.UWB_RANGING",
    ), sensitive = false),
    SENSORS(R.string.perm_sensors, listOf(
        "android.permission.BODY_SENSORS",
        "android.permission.BODY_SENSORS_BACKGROUND",
        "android.permission.ACTIVITY_RECOGNITION",
    )),
    NOTIFICATIONS(R.string.perm_notifications, listOf("android.permission.POST_NOTIFICATIONS"), sensitive = false),
    INTERNET(R.string.perm_internet, listOf("android.permission.INTERNET"), sensitive = false, firewall = true),
    CLIPBOARD(R.string.perm_clipboard, appOp = "READ_CLIPBOARD"),
    BACKGROUND_POPUPS(R.string.perm_background_popups, appOp = "10021", miui = true),
    LOCK_SCREEN(R.string.perm_lock_screen, appOp = "10020", miui = true),
    ;

    val label: String get() = str(labelRes)
    val isAppOp get() = appOp != null
}

enum class PermState { GRANTED, DENIED, DEFAULT }

/** What to do with a group in a batch change. */
enum class PermChange { KEEP, ALLOW, DENY }

class PermissionRepository(
    private val context: Context,
    private val userId: Int,
    private val firewall: FirewallRepository,
) {

    private val pm = context.packageManager
    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    @Suppress("DEPRECATION")
    private fun packageInfo(pkg: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
        }
    }.getOrNull()

    /**
     * pkg -> group -> state, only for groups the app requests (app-op groups: always listed).
     * Runtime state comes from PackageManager; app-ops from a few shell queries.
     */
    suspend fun load(pkgs: Collection<String>): Map<String, Map<PermGroup, PermState>> = withContext(Dispatchers.IO) {
        val ops = PermGroup.entries.filter { it.isAppOp }.associateWith { g ->
            val allowed = queryOp(g.appOp!!, "allow")
            val ignored = (queryOp(g.appOp, "ignore") ?: emptySet()) + (queryOp(g.appOp, "deny") ?: emptySet())
            allowed to ignored
        }
        val blocked = firewall.blocked
        pkgs.associateWith { pkg ->
            val info = packageInfo(pkg)
            val requested = info?.requestedPermissions.orEmpty()
            val flags = info?.requestedPermissionsFlags ?: IntArray(0)
            val granted = requested.filterIndexed { i, _ ->
                (flags.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            }.toSet()

            buildMap {
                PermGroup.entries.forEach { g ->
                    if (g.firewall) {
                        if ("android.permission.INTERNET" in requested) {
                            put(g, if (pkg in blocked) PermState.DENIED else PermState.GRANTED)
                        }
                    } else if (g.isAppOp) {
                        val (allowed, ignored) = ops.getValue(g)
                        // MIUI op not supported on this ROM: leave it out.
                        if (g.miui && allowed == null) return@forEach
                        put(g, when (pkg) {
                            in ignored -> PermState.DENIED
                            in allowed.orEmpty() -> PermState.GRANTED
                            else -> if (g.miui) PermState.DEFAULT else PermState.GRANTED
                        })
                    } else {
                        val req = g.permissions.filter { it in requested }
                        if (req.isNotEmpty()) {
                            put(g, if (req.any { it in granted }) PermState.GRANTED else PermState.DENIED)
                        }
                    }
                }
            }
        }
    }

    /** Packages with [op] in [mode], or null if the query isn't supported. */
    private suspend fun queryOp(op: String, mode: String): Set<String>? {
        val r = ShizukuShell.exec("cmd appops query-op --user $userId $op $mode")
        if (!r.ok || r.output.contains("Error", true) || r.output.contains("Exception", true) ||
            r.output.contains("Unknown", true)
        ) return null
        return r.output.lineSequence().map { it.trim() }.filter { pkgRe.matches(it) }.toSet()
    }

    /** Applies the changes for one app and returns one result line per changed group. */
    suspend fun apply(pkg: String, changes: Map<PermGroup, PermChange>): List<ActionResult> {
        if (!pkgRe.matches(pkg)) return listOf(ActionResult(pkg, "Permissions", false, "Invalid package name"))
        val requested = packageInfo(pkg)?.requestedPermissions.orEmpty().toSet()
        val results = changes.filterValues { it != PermChange.KEEP }.map { (g, change) ->
            val allow = change == PermChange.ALLOW
            val label = "${if (allow) "Allow" else "Deny"} ${g.label}"
            if (g.firewall) {
                firewall.setBlocked(pkg, block = !allow)
            } else if (g.isAppOp) {
                val r = ShizukuShell.exec("cmd appops set --user $userId $pkg ${g.appOp} ${if (allow) "allow" else "ignore"}")
                val ok = r.ok && !r.output.contains("Error", true) && !r.output.contains("Exception", true)
                ActionResult(pkg, label, ok, if (ok) "Done" else r.output.ifBlank { "exit ${r.exitCode}" })
            } else {
                val perms = g.permissions.filter { it in requested }
                if (perms.isEmpty()) return@map ActionResult(pkg, label, true, "Not requested by this app")
                val errors = perms.mapNotNull { p ->
                    val r = ShizukuShell.exec("pm ${if (allow) "grant" else "revoke"} --user $userId $pkg $p")
                    val failed = !r.ok || r.output.contains("Exception", true) || r.output.contains("Error", true)
                    if (failed) "${p.substringAfterLast('.')}: ${r.output.lineSequence().firstOrNull { it.isNotBlank() } ?: "exit ${r.exitCode}"}"
                    else null
                }
                // Some permissions in a group may not apply (e.g. old storage perms on new Android):
                // the change counts as done if at least one permission changed.
                val ok = errors.size < perms.size
                ActionResult(
                    pkg, label, ok,
                    when {
                        errors.isEmpty() -> "Done"
                        ok -> "Done (skipped: ${errors.joinToString { it.substringBefore(':') }})"
                        else -> errors.first() + if ("fixed" in errors.first().lowercase())
                            "\nThe system marks this permission as fixed for this app." else ""
                    },
                )
            }
        }
        // Internet changes are logged by the firewall itself.
        val groups = changes.filterValues { it != PermChange.KEEP }.keys.toList()
        results.forEachIndexed { i, r -> if (!groups[i].firewall) ActivityLog.record(r) }
        return results
    }
}
