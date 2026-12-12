package io.github.bortokox.xiaomiutilitytool.data

import io.github.bortokox.xiaomiutilitytool.App
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/**
 * How to reverse a logged change. [kind] names the operation (see [ActivityUndo]), [args]
 * holds its parameters as strings so the entry survives app updates.
 */
data class Undo(val kind: String, val args: Map<String, String>) {
    operator fun get(key: String): String? = args[key]

    companion object {
        const val APP_RESTORE = "app_restore"   // pkg
        const val APP_ACTION = "app_action"     // pkg, action (Action name)
        const val POWER = "power"               // pkg, option, enable
        const val FIREWALL = "firewall"         // pkg, block
        const val LANG = "lang"                 // pkg, tag ("" = follow system)
        const val DNS = "dns"                   // mode, host
        const val NETWORK = "network"           // enable
        const val SYS_LOCALE = "syslocale"      // tags, hour
        const val CHANNEL = "channel"           // pkg, label, id, name, mute

        fun of(kind: String, vararg args: Pair<String, Any?>) =
            Undo(kind, args.associate { (k, v) -> k to (v?.toString() ?: "") })
    }
}

data class LogEntry(
    val id: Long,
    val time: Long,
    val pkg: String,
    val label: String,
    val ok: Boolean,
    val message: String,
    val undo: Undo?,
    val undone: Boolean = false,
) {
    val canUndo get() = ok && undo != null && !undone

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("t", time).put("pkg", pkg).put("label", label).put("ok", ok).put("msg", message)
        .put("undone", undone)
        .apply {
            undo?.let { u -> put("undo", JSONObject().put("kind", u.kind).put("args", JSONObject(u.args))) }
        }

    companion object {
        fun fromJson(o: JSONObject): LogEntry {
            val undo = o.optJSONObject("undo")?.let { u ->
                val a = u.optJSONObject("args") ?: JSONObject()
                Undo(u.getString("kind"), a.keys().asSequence().associateWith { a.getString(it) })
            }
            return LogEntry(
                o.getLong("id"), o.getLong("t"), o.optString("pkg"), o.optString("label"), o.optBoolean("ok"),
                o.optString("msg"), undo, o.optBoolean("undone"),
            )
        }
    }
}

/** JSON-lines file of [LogEntry], newest last, capped at [max] entries. Thread-safe. */
class ActivityStore(private val file: File, private val max: Int = 2000) {
    private var cache: MutableList<LogEntry>? = null

    @Synchronized
    private fun list(): MutableList<LogEntry> = cache ?: runCatching {
        if (!file.exists()) mutableListOf()
        else file.readLines().mapNotNullTo(mutableListOf()) { line ->
            line.takeIf { it.isNotBlank() }?.let { runCatching { LogEntry.fromJson(JSONObject(it)) }.getOrNull() }
        }
    }.getOrDefault(mutableListOf()).also { cache = it }

    @Synchronized
    fun entries(): List<LogEntry> = list().toList()

    @Synchronized
    fun add(entry: LogEntry): LogEntry {
        val l = list()
        val e = entry.copy(id = (l.lastOrNull()?.id ?: 0L) + 1)
        l += e
        if (l.size > max) {
            repeat(l.size - max) { l.removeAt(0) }
            rewrite(l)
        } else {
            runCatching { file.appendText(e.toJson().toString() + "\n") }
        }
        return e
    }

    @Synchronized
    fun markUndone(id: Long) {
        val l = list()
        val i = l.indexOfFirst { it.id == id }
        if (i < 0) return
        l[i] = l[i].copy(undone = true)
        rewrite(l)
    }

    @Synchronized
    fun clear() {
        list().clear()
        file.delete()
    }

    private fun rewrite(l: List<LogEntry>) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(l.joinToString("") { it.toJson().toString() + "\n" })
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }
}

/**
 * Everything the app changed on the phone, with a way to reverse most of it. Repositories
 * record their own actions here, so every screen (and the setup wizard, restores, the ad
 * killer...) is covered without extra code in the UI.
 */
object ActivityLog {
    private val store by lazy { ActivityStore(File(App.instance.filesDir, "activity.jsonl")) }
    private val _revision = MutableStateFlow(0)

    /** Bumped on every change, so screens showing the log can refresh. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun entries(): List<LogEntry> = store.entries()

    /** Records [result]; [undo] only for successful changes that can be reversed. Returns [result]. */
    fun record(result: ActionResult, undo: Undo? = null): ActionResult {
        runCatching {
            store.add(
                LogEntry(0, System.currentTimeMillis(), result.pkg, result.action, result.ok, result.message,
                    undo.takeIf { result.ok })
            )
            _revision.value++
        }
        return result
    }

    fun recordAll(results: List<ActionResult>): List<ActionResult> = results.onEach { record(it) }

    fun markUndone(id: Long) {
        store.markUndone(id)
        _revision.value++
    }

    fun clear() {
        store.clear()
        _revision.value++
    }
}
