package io.github.bortokox.xiaomiutilitytool.translate

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.ApkInstaller
import io.github.bortokox.xiaomiutilitytool.data.InstallPlan
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** An APK (with its split APKs) to translate. */
data class ApkSource(
    val pkg: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val apks: List<File>,
    /** True when it is the app installed on this phone (needs uninstalling to replace). */
    val installed: Boolean,
)

data class TranslatedApk(val source: ApkSource, val apks: List<File>, val replaced: Int, val found: Int)

/**
 * Experimental: translate the Chinese UI text inside an APK and build a re-signed copy.
 *
 * The copy has a different signature, so Android only installs it after the original app is
 * uninstalled (which deletes its data), and it can't be updated from a store any more. The
 * original APKs of an installed app are kept so it can be put back.
 */
class ApkTranslateRepository(private val context: Context, private val userId: Int) {

    private val installer = ApkInstaller(context, userId)

    /** Shared storage the Shizuku shell can read. */
    private fun root(): File = File(context.getExternalFilesDir(null) ?: error("Shared storage not available"), "translate")
    private fun originalsDir(pkg: String) = File(root(), "originals/$pkg")
    private fun outDir(pkg: String) = File(root(), "out/$pkg")

    fun fromInstalled(pkg: String): ApkSource {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(pkg, 0)
        val ai = info.applicationInfo ?: error("No application info")
        require(ai.flags and ApplicationInfo.FLAG_SYSTEM == 0) { str(R.string.tr_err_system) }
        val files = listOf(ai.sourceDir) + ai.splitSourceDirs.orEmpty()
        @Suppress("DEPRECATION")
        val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return ApkSource(pkg, ai.loadLabel(pm).toString(), info.versionName, code, files.map(::File), installed = true)
    }

    /** Uses the installer's staging (APK / APKS / XAPK / zip). */
    suspend fun fromFiles(uris: List<Uri>): ApkSource {
        val plan = installer.prepare(uris)
        return ApkSource(plan.pkg, plan.label, plan.versionName, plan.versionCode, plan.apks, installed = false)
    }

    suspend fun analyze(src: ApkSource): ApkTextRewriter.Analysis = withContext(Dispatchers.IO) {
        val parts = src.apks.map { ApkTextRewriter.analyze(it) }
        ApkTextRewriter.Analysis(parts.flatMap { it.chinese }.toSet(), parts.sumOf { it.total }, parts.sumOf { it.files })
    }

    suspend fun translate(src: ApkSource, onProgress: (Int, Int) -> Unit): TranslatedApk {
        val analysis = analyze(src)
        require(analysis.chinese.isNotEmpty()) { str(R.string.tr_err_no_text) }
        val pieces = analysis.chinese.flatMap { Cjk.pieces(it) }.toSet()
        val pieceMap = TranslationEngine.translatePieces(pieces, onProgress)
        require(pieceMap.isNotEmpty()) { str(R.string.tr_err_translate) }
        return withContext(Dispatchers.IO) {
            val map = analysis.chinese.mapNotNull { s -> Cjk.translate(s) { pieceMap[it] }?.let { s to it } }.toMap()
            val out = outDir(src.pkg).apply { deleteRecursively(); mkdirs() }
            val (key, cert) = SigningKey.get()
            var replaced = 0
            val files = src.apks.mapIndexed { i, f ->
                val tmp = File(out, "tmp-$i.apk")
                replaced += ApkTextRewriter.rewrite(f, tmp, map)
                val name = if (i == 0) "base.apk" else "split$i.apk"
                File(out, name).also { ApkSigning.sign(tmp, it, key, cert); tmp.delete() }
            }
            // Keep the original APKs of an installed app so it can be restored.
            if (src.installed) {
                val orig = originalsDir(src.pkg).apply { deleteRecursively(); mkdirs() }
                src.apks.forEachIndexed { i, f -> f.copyTo(File(orig, if (i == 0) "base.apk" else "split$i.apk"), overwrite = true) }
                File(orig, "label.txt").writeText(src.label)
            }
            TranslatedApk(src, files, replaced, analysis.chinese.size)
        }
    }

    private fun plan(src: ApkSource, files: List<File>) = InstallPlan(
        apks = files, obbs = emptyList(), pkg = src.pkg, label = src.label, versionName = src.versionName,
        versionCode = src.versionCode, installedVersionCode = null, installedVersionName = null,
    )

    private fun isInstalled(pkg: String) = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    /**
     * Installs the translated APKs. An installed copy with another signature is uninstalled first;
     * if the new install fails, the original is put back.
     */
    suspend fun install(t: TranslatedApk): ActionResult {
        val pkg = t.source.pkg
        val label = str(R.string.tr_install_label, t.source.label)
        if (isInstalled(pkg)) {
            val u = ShizukuShell.exec("pm uninstall $pkg")
            if (!u.output.contains("Success")) return ActionResult(pkg, label, false, u.output.ifBlank { "uninstall failed" })
        }
        val r = installer.install(plan(t.source, t.apks), allowDowngrade = true, grantAll = false)
        if (!r.ok && originals().any { it.first == pkg }) {
            val back = restoreFiles(pkg)
            return r.copy(message = r.message + "\n" + str(if (back.ok) R.string.tr_original_back else R.string.tr_original_failed))
        }
        return r.copy(action = label)
    }

    /** Installed apps whose original APKs are kept: (pkg, label). */
    fun originals(): List<Pair<String, String>> =
        File(root(), "originals").listFiles().orEmpty().filter { File(it, "base.apk").exists() }
            .map { it.name to (File(it, "label.txt").takeIf { f -> f.exists() }?.readText() ?: it.name) }

    suspend fun restoreOriginal(pkg: String): ActionResult {
        if (isInstalled(pkg)) {
            val u = ShizukuShell.exec("pm uninstall $pkg")
            if (!u.output.contains("Success")) return ActionResult(pkg, str(R.string.tr_restore_label), false, u.output)
        }
        val r = restoreFiles(pkg)
        if (r.ok) originalsDir(pkg).deleteRecursively()
        return r.copy(action = str(R.string.tr_restore_label))
    }

    private suspend fun restoreFiles(pkg: String): ActionResult {
        val dir = originalsDir(pkg)
        val files = dir.listFiles().orEmpty().filter { it.name.endsWith(".apk") }
            .sortedBy { if (it.name == "base.apk") "" else it.name }
        val label = File(dir, "label.txt").takeIf { it.exists() }?.readText() ?: pkg
        val src = ApkSource(pkg, label, null, 0, files, installed = false)
        return installer.install(plan(src, files), allowDowngrade = true, grantAll = false)
    }

    fun forgetOriginal(pkg: String) { originalsDir(pkg).deleteRecursively() }

    /** Writes the translated APK (or an .apks bundle of all splits) to [uri]. */
    suspend fun export(t: TranslatedApk, uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)!!.use { os ->
            if (t.apks.size == 1) t.apks[0].inputStream().use { it.copyTo(os) }
            else ZipOutputStream(os).use { z ->
                t.apks.forEach { f -> z.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
        }
    }

    fun exportName(t: TranslatedApk) =
        "${t.source.label}-${t.source.versionName ?: t.source.versionCode}-${TranslationEngine.target.value}" +
            if (t.apks.size == 1) ".apk" else ".apks"
}
