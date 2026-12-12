package io.github.bortokox.xiaomiutilitytool.translate

import android.content.Context
import io.github.bortokox.xiaomiutilitytool.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checked translations of common MIUI / HyperOS / Android UI terms, used before machine
 * translation (which gets short labels like "开" or "我的" wrong). The list ships in the app
 * (assets/phrasebook.json) and a newer copy is downloaded from the GitHub repo, so it can be
 * improved without a new APK.
 */
object Phrasebook {
    private const val FORMAT = "xiaomi-utility-tool-phrasebook"
    private const val URL_LIST =
        "https://raw.githubusercontent.com/Bortokox/XiaomiUtilityTool/main/app/src/main/assets/phrasebook.json"
    private const val DAY = 24L * 60 * 60 * 1000

    /** zh -> (language -> translation) */
    @Volatile private var phrases: Map<String, Map<String, String>> = emptyMap()
    @Volatile private var loaded = false

    private val context: Context get() = App.instance
    private val cache get() = File(context.filesDir, "phrasebook.json")
    private val prefs get() = context.getSharedPreferences("translate", Context.MODE_PRIVATE)

    val size: Int get() { ensureLoaded(); return phrases.size }

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        val bundled = runCatching { context.assets.open("phrasebook.json").bufferedReader().use { parse(it.readText()) } }.getOrNull()
        val cached = runCatching { parse(cache.readText()) }.getOrNull()
        // The downloaded copy wins, but never loses phrases the bundled one has.
        phrases = (bundled.orEmpty().keys + cached.orEmpty().keys).associateWith { k ->
            bundled.orEmpty()[k].orEmpty() + cached.orEmpty()[k].orEmpty()
        }
        loaded = true
    }

    private fun parse(text: String): Map<String, Map<String, String>> {
        val o = JSONObject(text)
        require(o.optString("format") == FORMAT) { "Not a phrasebook" }
        val p = o.getJSONObject("phrases")
        return p.keys().asSequence().associateWith { zh ->
            val t = p.getJSONObject(zh)
            t.keys().asSequence().associateWith { t.getString(it) }.filterValues { it.isNotBlank() }
        }
    }

    private val trailing = Regex("[\\s：:。！!？?…．.、，,]+$")

    /** Translation of a whole piece of text, or null if it isn't in the phrasebook. */
    fun lookup(piece: String, target: String): String? {
        ensureLoaded()
        val lang = target.substringBefore('-').lowercase()
        val p = piece.trim()
        phrases[p]?.get(lang)?.let { return it }
        val tail = trailing.find(p)?.value ?: return null
        val core = p.removeSuffix(tail)
        val t = phrases[core]?.get(lang) ?: return null
        // Keep the punctuation, in its Western form.
        val westernTail = tail.trim().map { c ->
            when (c) { '：' -> ':'; '。', '．' -> '.'; '！' -> '!'; '？' -> '?'; '，', '、' -> ','; else -> c }
        }.joinToString("")
        return t + westernTail
    }

    /** Downloads the latest phrasebook at most once a day. Returns the phrase count. */
    suspend fun refresh(force: Boolean = false): Int = withContext(Dispatchers.IO) {
        val last = prefs.getLong("phrasebook_checked", 0)
        if (!force && System.currentTimeMillis() - last < DAY) return@withContext size
        val conn = (URL(URL_LIST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000; readTimeout = 8_000
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            require(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            parse(text)                      // validate before caching
            cache.writeText(text)
            prefs.edit().putLong("phrasebook_checked", System.currentTimeMillis()).apply()
            synchronized(this@Phrasebook) { loaded = false }
            size
        } finally {
            conn.disconnect()
        }
    }
}
