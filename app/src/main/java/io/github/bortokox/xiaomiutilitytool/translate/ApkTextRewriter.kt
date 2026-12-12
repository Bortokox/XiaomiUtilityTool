package io.github.bortokox.xiaomiutilitytool.translate

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Finds and replaces UI text inside an APK: the resource table (strings.xml values) and
 * compiled XML (text hardcoded in layouts, app/activity labels in the manifest).
 * Text inside the code (dex), native libraries, web pages, images or downloaded from a
 * server is out of reach.
 *
 * The result is unsigned; sign it with [ApkSigning] before installing.
 */
object ApkTextRewriter {

    data class Analysis(
        /** Distinct Chinese strings found. */
        val chinese: Set<String>,
        /** Distinct strings looked at (all languages). */
        val total: Int,
        /** Files inside the APK that contain Chinese text. */
        val files: Int,
    )

    private fun isTextFile(name: String) = name == "resources.arsc" || name == "AndroidManifest.xml" ||
        (name.startsWith("res/") && name.endsWith(".xml"))

    private val oldSignature = Regex("^META-INF/([^/]+\\.(SF|RSA|DSA|EC)|MANIFEST\\.MF)$", RegexOption.IGNORE_CASE)

    fun analyze(apk: File): Analysis {
        val chinese = HashSet<String>()
        val all = HashSet<String>()
        var files = 0
        ZipFile(apk).use { z ->
            for (e in z.entries()) {
                if (e.isDirectory || !isTextFile(e.name)) continue
                val bytes = z.getInputStream(e).use { it.readBytes() }
                if (!StringPool.supports(bytes)) continue
                val strings = runCatching { StringPool.strings(bytes) }.getOrDefault(emptyList())
                all += strings
                val zh = strings.filter { Cjk.has(it) }
                if (zh.isNotEmpty()) files++
                chinese += zh
            }
        }
        return Analysis(chinese, all.size, files)
    }

    /**
     * Copies [input] to [output], replacing strings with [translations] (original -> new).
     * Old v1 signature files are dropped. Returns the number of strings replaced.
     */
    fun rewrite(input: File, output: File, translations: Map<String, String>): Int {
        var replaced = 0
        ZipFile(input).use { z ->
            ZipOutputStream(output.outputStream().buffered()).use { out ->
                val seen = HashSet<String>()
                for (e in z.entries()) {
                    if (oldSignature.matches(e.name) || !seen.add(e.name)) continue
                    var data = z.getInputStream(e).use { it.readBytes() }
                    if (!e.isDirectory && isTextFile(e.name) && StringPool.supports(data)) {
                        runCatching {
                            StringPool.rewrite(data) { s -> translations[s]?.also { replaced++ } }
                        }.getOrNull()?.let { data = it }
                    }
                    val ne = ZipEntry(e.name)
                    ne.time = e.time
                    // resources.arsc must stay uncompressed (required from Android 11 for targetSdk 30+).
                    val stored = e.method == ZipEntry.STORED || e.name == "resources.arsc"
                    if (stored) {
                        ne.method = ZipEntry.STORED
                        ne.size = data.size.toLong()
                        ne.compressedSize = data.size.toLong()
                        ne.crc = CRC32().apply { update(data) }.value
                    } else {
                        ne.method = ZipEntry.DEFLATED
                    }
                    out.putNextEntry(ne)
                    out.write(data)
                    out.closeEntry()
                }
            }
        }
        return replaced
    }
}
