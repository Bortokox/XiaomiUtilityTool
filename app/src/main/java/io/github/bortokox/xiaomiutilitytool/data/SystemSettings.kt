package io.github.bortokox.xiaomiutilitytool.data

import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.util.str

/**
 * Global settings this app changes (Private DNS, internet check, time server) that a system
 * update may reset. Kept in backups and in the update snapshot.
 */
object SystemSettings {
    /** Write order matters: the DNS hostname must be set before the mode that uses it. */
    val KEYS = listOf(
        "private_dns_specifier", "private_dns_mode",
        "captive_portal_https_url", "captive_portal_http_url", "captive_portal_fallback_url",
        "captive_portal_other_fallback_urls", "ntp_server",
    )
    private val VALUE_RE = Regex("^[A-Za-z0-9:/._?=&,-]{1,512}$")

    fun valid(key: String, value: String) = key in KEYS && VALUE_RE.matches(value)

    /** Current values; unset keys are left out. */
    suspend fun read(): Map<String, String> {
        val r = ShizukuShell.exec(KEYS.joinToString("; ") { "echo \"$it=$(settings get global $it)\"" })
        if (!r.ok) return emptyMap()
        return r.output.lineSequence().mapNotNull { line ->
            val k = line.substringBefore('=', "").trim()
            val v = line.substringAfter('=', "").trim()
            if (k in KEYS && v.isNotEmpty() && v != "null") k to v else null
        }.toMap()
    }

    suspend fun write(key: String, value: String): ActionResult {
        val label = str(R.string.setting_action, key, value)
        if (!valid(key, value)) return ActionResult(key, label, false, "Invalid value")
        val r = ShizukuShell.exec("settings put global $key '$value'")
        return ActivityLog.record(ActionResult(key, label, r.ok, r.output.ifBlank { if (r.ok) "Done" else "exit ${r.exitCode}" }))
    }
}
