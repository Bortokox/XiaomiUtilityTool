package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the community bloatware list (bloatlist.json in the GitHub repo) so the list
 * can be updated without a new APK. The last good copy is cached for offline use; if
 * anything fails, the built-in list is used.
 */
class OnlineBloatList(private val context: Context) {

    private val cache get() = File(context.filesDir, "bloatlist.json")

    /** Loads the cached copy (fast, offline). Returns entry count, or null if none. */
    fun loadCached(): Int? = runCatching { install(cache.readText()) }.getOrNull()

    /** Fetches the latest list. Returns entry count, or throws. */
    suspend fun refresh(): Int = withContext(Dispatchers.IO) {
        val conn = (URL(URL_LIST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            require(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val n = install(text)          // validates before caching
            cache.writeText(text)
            n
        } finally {
            conn.disconnect()
        }
    }

    private fun install(text: String): Int {
        val o = JSONObject(text)
        require(o.optString("format") == FORMAT) { "Not a bloat list" }
        val pkgRe = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")
        val arr = o.getJSONArray("entries")
        val entries = (0 until arr.length()).mapNotNull { i ->
            val e = arr.getJSONObject(i)
            val pkg = e.optString("pkg")
            val cat = Category.entries.firstOrNull { it.name == e.optString("category") }
            val safety = Safety.entries.firstOrNull { it.name == e.optString("safety") }
            if (!pkgRe.matches(pkg) || cat == null || safety == null) null
            else BloatEntry(pkg, e.optString("name", pkg), e.optString("description"), cat, safety)
        }
        val prot = o.optJSONArray("protected")?.let { a ->
            (0 until a.length()).map { a.getString(it) }.filter { pkgRe.matches(it) }.toSet()
        }.orEmpty()
        BloatList.applyRemote(entries, prot)
        return entries.size
    }

    companion object {
        const val FORMAT = "xiaomi-utility-tool-bloatlist"
        const val URL_LIST = "https://raw.githubusercontent.com/Bortokox/XiaomiUtilityTool/main/bloatlist.json"
    }
}
