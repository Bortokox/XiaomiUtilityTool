package io.github.bortokox.xiaomiutilitytool.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val version: String, val pageUrl: String, val apkUrl: String?, val notes: String)

/** Checks the GitHub repo's latest release. */
object UpdateChecker {
    private const val API = "https://api.github.com/repos/Bortokox/XiaomiUtilityTool/releases/latest"

    /** The newer release, or null when up to date. Throws on network errors. */
    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            when (conn.responseCode) {
                404 -> return@withContext null // no releases published yet
                200 -> {}
                else -> error("GitHub returned HTTP ${conn.responseCode}")
            }
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = o.getString("tag_name").trim().removePrefix("v").removePrefix("V")
            if (compare(tag, currentVersion) <= 0) return@withContext null
            val assets = o.optJSONArray("assets")
            val apk = assets?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
            }
            UpdateInfo(tag, o.optString("html_url"), apk, o.optString("body").take(1500))
        } finally {
            conn.disconnect()
        }
    }

    /** Compares dotted versions numerically: 1.10 > 1.9. */
    fun compare(a: String, b: String): Int {
        val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}
