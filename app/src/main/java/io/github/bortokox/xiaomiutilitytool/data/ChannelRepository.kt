package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import android.util.Base64
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.shell.NotificationChannelTool
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.translate.Cjk
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One notification channel of an app. [importance] uses NotificationManager.IMPORTANCE_*. */
data class Channel(val id: String, val name: String, val desc: String, val importance: Int, val group: String?) {
    val muted get() = importance == 0

    /** Name/description look like ads, recommendations or news. */
    val promotional: Boolean by lazy {
        val text = "$id $name $desc".lowercase()
        PROMO_WORDS.any { it in text }
    }

    val chinese get() = Cjk.has(name) || Cjk.has(desc)

    private companion object {
        val PROMO_WORDS = listOf(
            "推荐", "推广", "营销", "广告", "活动", "优惠", "促销", "福利", "资讯", "热点", "新闻", "热门", "精选",
            "运营", "头条", "种草", "特惠", "红包", "签到",
            "promo", "recommend", "marketing", "advert", "offers", "deals", "campaign", "operation", "news", "discover",
        )
    }
}

data class AppChannels(val app: AppItem, val channels: List<Channel>)

/**
 * Lists and changes other apps' notification channels through [NotificationChannelTool],
 * which runs as the shell user. Remembers a channel's importance before muting it, so
 * unmuting restores it.
 */
class ChannelRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("channels", Context.MODE_PRIVATE)
    private val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

    private fun uid(pkg: String): Int? = runCatching { context.packageManager.getApplicationInfo(pkg, 0).uid }.getOrNull()

    private fun tool(args: String) =
        "CLASSPATH='${context.applicationInfo.sourceDir}' app_process /system/bin ${NotificationChannelTool::class.java.name} $args"

    /** Channels of [apps] that have any. Throws with the tool's message if the ROM refuses. */
    suspend fun load(apps: List<AppItem>): List<AppChannels> = withContext(Dispatchers.IO) {
        val byPkg = apps.filter { pkgRe.matches(it.pkg) }.associateBy { it.pkg }
        val args = byPkg.keys.mapNotNull { p -> uid(p)?.let { "$p:$it" } }
        val out = ArrayList<AppChannels>()
        var firstError: String? = null
        var anyOk = false
        args.chunked(150).forEach { chunk ->
            val r = ShizukuShell.exec(tool(chunk.joinToString(" ")))
            r.output.lineSequence().forEach { line ->
                if (line.startsWith("ERROR ")) firstError = firstError ?: line.removePrefix("ERROR ")
                if (!line.startsWith("{")) return@forEach
                val o = runCatching { JSONObject(line) }.getOrNull() ?: return@forEach
                val app = byPkg[o.optString("pkg")] ?: return@forEach
                if (o.has("error")) {
                    firstError = firstError ?: o.getString("error")
                    return@forEach
                }
                anyOk = true
                val arr = o.optJSONArray("channels") ?: return@forEach
                val list = (0 until arr.length()).map { i ->
                    val c = arr.getJSONObject(i)
                    Channel(
                        c.getString("id"), c.optString("name"), c.optString("desc"), c.optInt("importance", 3),
                        c.optString("group").takeIf { !c.isNull("group") && it.isNotEmpty() },
                    )
                }
                // "miscellaneous" is Android's fallback channel; alone it isn't worth listing
                if (list.any { it.id != "miscellaneous" }) out += AppChannels(app, list)
            }
        }
        if (!anyOk && args.isNotEmpty()) error(str(R.string.ch_unsupported, firstError ?: "no output"))
        out.sortedBy { it.app.label.lowercase() }
    }

    /** Mutes ([mute] = true) or restores channels; returns one result per channel. */
    suspend fun setMuted(items: List<Pair<AppItem, Channel>>, mute: Boolean): List<ActionResult> = withContext(Dispatchers.IO) {
        val entries = items.mapNotNull { (a, c) ->
            val uid = uid(a.pkg) ?: return@mapNotNull null
            val target = if (mute) 0 else prefs.getInt(key(a.pkg, c.id), DEFAULT_IMPORTANCE).coerceIn(1, 4)
            Triple(a to c, target, "${a.pkg}:$uid:$target:${encode(c.id)}")
        }
        val status = HashMap<String, String>() // "pkg b64" -> "OK" or reason
        entries.chunked(60).forEach { chunk ->
            val r = ShizukuShell.exec(tool("set " + chunk.joinToString(" ") { it.third }))
            r.output.lineSequence().forEach { line ->
                val p = line.split(' ', limit = 4)
                when {
                    p.size >= 3 && p[0] == "OK" -> status["${p[1]} ${p[2]}"] = "OK"
                    p.size >= 3 && p[0] == "FAIL" -> status["${p[1]} ${p[2]}"] = p.getOrElse(3) { "failed" }
                    line.startsWith("ERROR ") -> chunk.forEach { e -> status.putIfAbsent(e.third.split(':').let { "${it[0]} ${it[3]}" }, line) }
                }
            }
        }
        entries.map { (ac, target, _) ->
            val (a, c) = ac
            val s = status["${a.pkg} ${encode(c.id)}"] ?: "no answer"
            val ok = s == "OK"
            if (ok && mute && c.importance > 0) prefs.edit().putInt(key(a.pkg, c.id), c.importance).apply()
            ActivityLog.record(
                ActionResult(
                    a.pkg, "${a.label}: ${c.name.ifBlank { c.id }} → " + str(if (target == 0) R.string.ch_muted else R.string.ch_on),
                    ok, if (ok) str(R.string.ch_done) else s,
                ),
                Undo.of(Undo.CHANNEL, "pkg" to a.pkg, "label" to a.label, "id" to c.id, "name" to c.name,
                    "mute" to !mute, "importance" to target),
            )
        }
    }

    /** Opens the system settings page of one channel. */
    suspend fun openSettings(pkg: String, channelId: String): Boolean {
        if (!pkgRe.matches(pkg)) return false
        val id = channelId.replace("'", "'\\''")
        val r = ShizukuShell.exec(
            "am start -a android.settings.CHANNEL_NOTIFICATION_SETTINGS " +
                "--es android.provider.extra.APP_PACKAGE $pkg --es android.provider.extra.CHANNEL_ID '$id'"
        )
        return r.ok && !r.output.contains("Error", true)
    }

    private fun key(pkg: String, id: String) = "$pkg/$id"
    private fun encode(id: String) = Base64.encodeToString(id.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP)

    private companion object {
        const val DEFAULT_IMPORTANCE = 3
    }
}
