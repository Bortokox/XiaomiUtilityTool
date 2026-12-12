package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.util.str

/** Reverses [LogEntry]s. The reversing action is itself logged by the repository doing it. */
class ActivityUndo(private val context: Context) {
    private val apps by lazy { AppRepository(context) }
    private val power by lazy { PowerRepository(apps.userId) }

    suspend fun undo(entry: LogEntry): ActionResult {
        val u = entry.undo ?: return ActionResult(entry.pkg, entry.label, false, str(R.string.log_no_undo))
        val pkg = u["pkg"].orEmpty()
        val result = when (u.kind) {
            Undo.APP_RESTORE -> apps.restoreAny(pkg)
            Undo.APP_ACTION -> {
                val action = runCatching { Action.valueOf(u["action"].orEmpty()) }.getOrNull()
                    ?: return unknown(entry)
                apps.apply(AppItem(pkg, pkg, true, AppStatus.INSTALLED, BloatList.byPackage[pkg]), action)
            }
            Undo.POWER -> {
                val option = runCatching { PowerOption.valueOf(u["option"].orEmpty()) }.getOrNull()
                    ?: return unknown(entry)
                power.apply(pkg, option, u["enable"] == "true")
            }
            Undo.FIREWALL -> FirewallRepository(context).setBlocked(pkg, u["block"] == "true")
            Undo.LANG -> LanguageRepository(context, apps.userId).set(pkg, u["tag"]?.takeIf { it.isNotBlank() })
            Undo.DNS -> DnsRepository().set(
                when (u["mode"]) {
                    "hostname" -> u["host"]?.takeIf { it.isNotBlank() } ?: ""
                    "off" -> null
                    else -> ""
                }
            )
            Undo.NETWORK -> GlobalRepository(context, power).setGlobalNetwork(u["enable"] == "true")
            Undo.SYS_LOCALE -> {
                val tags = u["tags"]?.takeIf { it.isNotBlank() } ?: return unknown(entry)
                val hour = runCatching { HourFormat.valueOf(u["hour"].orEmpty()) }.getOrDefault(HourFormat.AUTO)
                GlobalRepository(context, power).setSystemLanguage(tags, hour)
            }
            Undo.CHANNEL -> {
                val mute = u["mute"] == "true"
                val app = AppItem(pkg, u["label"] ?: pkg, false, AppStatus.INSTALLED, null)
                // Muting saves the importance it replaces; unmuting reads the saved one back.
                val ch = Channel(u["id"].orEmpty(), u["name"].orEmpty(), "",
                    if (mute) u["importance"]?.toIntOrNull()?.coerceAtLeast(1) ?: 3 else 0, null)
                ChannelRepository(context).setMuted(listOf(app to ch), mute).firstOrNull()
                    ?: ActionResult(pkg, entry.label, false, "App not found")
            }
            else -> return unknown(entry)
        }
        if (result.ok) ActivityLog.markUndone(entry.id)
        return result
    }

    private fun unknown(e: LogEntry) = ActionResult(e.pkg, e.label, false, str(R.string.log_no_undo))
}
