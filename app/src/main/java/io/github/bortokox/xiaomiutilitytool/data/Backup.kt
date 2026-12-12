package io.github.bortokox.xiaomiutilitytool.data

import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backup file (JSON):
 * {
 *   "format": "xiaomi-utility-tool-backup", "version": 1,
 *   "created": "2026-12-11T22:30:00", "device": "Xiaomi 23127PN0CC", "rom": "OS1.0.x.0.UNCCNXM",
 *   "removed":  ["com.miui.analytics", ...],
 *   "disabled": ["com.miui.video", ...],
 *   "power": { "com.tencent.mm": ["WHITELIST", "AUTOSTART", "NO_RESTRICTIONS", "LOCK_RECENTS"], ... },
 *   "languages": { "com.miui.weather2": "en-US", ... }      (per-app language, Android 13+)
 *   "settings": { "private_dns_mode": "hostname", ... }       (see [SystemSettings])
 * }
 */
data class Backup(
    val created: String,
    val device: String,
    val rom: String,
    val removed: Set<String>,
    val disabled: Set<String>,
    val power: Map<String, Set<PowerOption>>,
    val languages: Map<String, String> = emptyMap(),
    val settings: Map<String, String> = emptyMap(),
) {
    fun toJson(): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("created", created)
        put("device", device)
        put("rom", rom)
        put("removed", JSONArray(removed.sorted()))
        put("disabled", JSONArray(disabled.sorted()))
        put("power", JSONObject().apply {
            power.toSortedMap().forEach { (pkg, opts) ->
                put(pkg, JSONArray(opts.sortedBy { it.ordinal }.map { it.name }))
            }
        })
        put("languages", JSONObject().apply { languages.toSortedMap().forEach { (p, t) -> put(p, t) } })
        put("settings", JSONObject().apply { settings.forEach { (k, v) -> put(k, v) } })
    }.toString(2)

    companion object {
        const val FORMAT = "xiaomi-utility-tool-backup"

        /** Backups made before the app was renamed (as "CN Debloater") are still accepted. */
        private val ACCEPTED_FORMATS = setOf(FORMAT, "cn-debloater-backup")
        const val VERSION = 1

        fun create(
            apps: List<AppItem>,
            power: Map<String, PowerStatus>,
            languages: Map<String, String> = emptyMap(),
            settings: Map<String, String> = emptyMap(),
        ): Backup {
            val installed = apps.filter { it.status != AppStatus.REMOVED }.map { it.pkg }.toSet()
            val powerOpts = power.filterKeys { it in installed }.mapValues { (_, s) -> options(s) }
                .filterValues { it.isNotEmpty() }
            return Backup(
                created = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()),
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                rom = Build.DISPLAY,
                removed = apps.filter { it.status == AppStatus.REMOVED }.map { it.pkg }.toSet(),
                disabled = apps.filter { it.status == AppStatus.DISABLED }.map { it.pkg }.toSet(),
                power = powerOpts,
                languages = languages.filter { (p, t) -> p in installed && t.isNotBlank() },
                settings = settings.filter { (k, v) -> SystemSettings.valid(k, v) },
            )
        }

        fun options(s: PowerStatus): Set<PowerOption> = buildSet {
            if (s.whitelisted) add(PowerOption.WHITELIST)
            if (s.autostart == true) add(PowerOption.AUTOSTART)
            if (s.noRestrictions == true) add(PowerOption.NO_RESTRICTIONS)
            if (s.lockedInRecents == true) add(PowerOption.LOCK_RECENTS)
        }

        /** Throws IllegalArgumentException with a readable message on bad input. */
        fun parse(text: String): Backup {
            val o = runCatching { JSONObject(text) }.getOrElse {
                throw IllegalArgumentException("Not a valid backup file (not JSON).")
            }
            require(o.optString("format") in ACCEPTED_FORMATS) { "Not a Xiaomi Utility Tool backup file." }
            require(o.optInt("version") <= VERSION) { "Backup was made by a newer app version." }
            fun strings(a: JSONArray?) = buildSet { if (a != null) for (i in 0 until a.length()) add(a.getString(i)) }
            val power = mutableMapOf<String, Set<PowerOption>>()
            o.optJSONObject("power")?.let { p ->
                p.keys().forEach { pkg ->
                    power[pkg] = strings(p.optJSONArray(pkg))
                        .mapNotNull { name -> PowerOption.entries.firstOrNull { it.name == name } }
                        .toSet()
                }
            }
            return Backup(
                created = o.optString("created"),
                device = o.optString("device"),
                rom = o.optString("rom"),
                removed = strings(o.optJSONArray("removed")),
                disabled = strings(o.optJSONArray("disabled")),
                power = power.filterValues { it.isNotEmpty() },
                languages = buildMap {
                    o.optJSONObject("languages")?.let { l ->
                        l.keys().forEach { k -> l.optString(k).takeIf { it.isNotBlank() }?.let { put(k, it) } }
                    }
                },
                settings = buildMap {
                    o.optJSONObject("settings")?.let { st ->
                        st.keys().forEach { k -> st.optString(k).takeIf { SystemSettings.valid(k, it) }?.let { put(k, it) } }
                    }
                },
            )
        }
    }
}

/** What restoring a [Backup] would change on this device right now. */
data class RestorePlan(
    val backup: Backup,
    val toRemove: List<AppItem>,
    val toDisable: List<AppItem>,
    val power: List<Pair<AppItem, Set<PowerOption>>>,
    val languages: List<Pair<AppItem, String>>,
    /** Global settings (key to value) that differ from the backup, in [SystemSettings.KEYS] order. */
    val settings: List<Pair<String, String>>,
    /** Packages in the backup that don't exist on this device (or are protected). */
    val skipped: Int,
) {
    val isEmpty get() = toRemove.isEmpty() && toDisable.isEmpty() && power.isEmpty() && languages.isEmpty() && settings.isEmpty()
    val size get() = toRemove.size + toDisable.size + power.size + languages.size + settings.size

    companion object {
        fun build(
            backup: Backup,
            apps: List<AppItem>,
            power: Map<String, PowerStatus>,
            locales: Map<String, String> = emptyMap(),
            currentSettings: Map<String, String>? = null,
        ): RestorePlan {
            val byPkg = apps.associateBy { it.pkg }
            var skipped = 0
            fun lookup(pkg: String): AppItem? =
                byPkg[pkg]?.takeIf { !it.isProtected } ?: run { skipped++; null }

            val toRemove = backup.removed.mapNotNull(::lookup).filter { it.status != AppStatus.REMOVED }
            val toDisable = backup.disabled.filter { it !in backup.removed }.mapNotNull(::lookup)
                .filter { it.status == AppStatus.INSTALLED }
            val removing = toRemove.map { it.pkg }.toSet()
            val powerList = backup.power.mapNotNull { (pkg, opts) ->
                val item = byPkg[pkg] ?: run { skipped++; return@mapNotNull null }
                if (item.status == AppStatus.REMOVED || pkg in removing) return@mapNotNull null
                val cur = power[pkg]
                // only options that aren't already on
                val missing = opts.filterTo(mutableSetOf()) { o ->
                    when (o) {
                        PowerOption.WHITELIST -> cur?.whitelisted != true
                        PowerOption.AUTOSTART -> cur?.autostart != true
                        PowerOption.NO_RESTRICTIONS -> cur?.noRestrictions != true
                        PowerOption.LOCK_RECENTS -> cur?.lockedInRecents != true
                    }
                }
                if (missing.isEmpty()) null else item to missing
            }
            val langList = backup.languages.mapNotNull { (pkg, tag) ->
                val item = byPkg[pkg] ?: run { skipped++; return@mapNotNull null }
                if (item.status == AppStatus.REMOVED || pkg in removing) return@mapNotNull null
                if (locales[pkg]?.substringBefore(',').equals(tag.substringBefore(','), true)) null
                else item to tag.substringBefore(',')
            }
            val settingsList = if (currentSettings == null) emptyList()
            else SystemSettings.KEYS.mapNotNull { k ->
                backup.settings[k]?.takeIf { it != currentSettings[k] }?.let { k to it }
            }
            return RestorePlan(backup, toRemove, toDisable, powerList, langList, settingsList, skipped)
        }
    }
}
