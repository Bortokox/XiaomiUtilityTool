package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Remembers the state the user left the phone in (removed / disabled apps, background
 * settings, app languages, system settings) together with the system build it was saved on.
 * HyperOS / MIUI updates often bring removed apps back and reset settings: when the build
 * changes, the snapshot shows what to re-apply.
 */
class UpdateWatch(context: Context) {
    private val prefs = context.getSharedPreferences("update_watch", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "snapshot.json")

    val currentBuild: String get() = Build.FINGERPRINT

    /** Build the snapshot belongs to. */
    val snapshotBuild: String? get() = prefs.getString(KEY_BUILD, null)

    /** Human-readable ROM version the snapshot belongs to. */
    val snapshotRom: String? get() = prefs.getString(KEY_ROM, null)

    fun snapshot(): Backup? = runCatching { Backup.parse(file.readText()) }.getOrNull()

    /** True when the system was updated since the snapshot was saved. */
    fun updated(): Boolean = snapshotBuild != null && snapshotBuild != currentBuild && file.exists()

    /** Saves [b] as the state of the current build. */
    fun save(b: Backup) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(b.toJson())
        tmp.renameTo(file)
        prefs.edit().putString(KEY_BUILD, currentBuild).putString(KEY_ROM, Build.DISPLAY).apply()
    }

    var notify: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY, true)
        set(v) = prefs.edit().putBoolean(KEY_NOTIFY, v).apply()

    /** Build a notification was already shown for. */
    var notifiedFor: String?
        get() = prefs.getString(KEY_NOTIFIED, null)
        set(v) = prefs.edit().putString(KEY_NOTIFIED, v).apply()

    private companion object {
        const val KEY_BUILD = "build"
        const val KEY_ROM = "rom"
        const val KEY_NOTIFY = "notify"
        const val KEY_NOTIFIED = "notified_for"
    }
}
