package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/** Files ready to install, plus what they contain. */
data class InstallPlan(
    val apks: List<File>,
    /** OBB file -> target path relative to /sdcard (e.g. Android/obb/<pkg>/main.1.<pkg>.obb). */
    val obbs: List<Pair<File, String>>,
    val pkg: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    /** Version code currently installed, or null if not installed. */
    val installedVersionCode: Long?,
    val installedVersionName: String?,
) {
    val totalSize: Long get() = apks.sumOf { it.length() }
    val kind: String
        get() = when {
            installedVersionCode == null -> "New install"
            versionCode > installedVersionCode -> "Update"
            versionCode == installedVersionCode -> "Reinstall"
            else -> "Downgrade"
        }
}

/**
 * Installs APK / split APK bundles (APKS, XAPK, ZIP of APKs) through Shizuku with a
 * `pm install-create / install-write / install-commit` session. This bypasses MIUI's
 * own installer screen (security scan, timers, "use the app store" prompts).
 */
class ApkInstaller(private val context: Context, private val userId: Int) {

    private val pm = context.packageManager

    /** Staging folder the Shizuku shell can read (/sdcard/Android/data/<pkg>/files/install). */
    private fun stagingDir(): File {
        val base = context.getExternalFilesDir(null) ?: error("Shared storage not available")
        return File(base, "install")
    }

    fun cleanup() {
        runCatching { stagingDir().deleteRecursively() }
    }

    /** Copies/extracts the picked files and reads the package info. Throws with a readable message. */
    suspend fun prepare(uris: List<Uri>): InstallPlan = withContext(Dispatchers.IO) {
        require(uris.isNotEmpty()) { "No file selected" }
        val dir = stagingDir().apply { deleteRecursively(); mkdirs() }
        val apks = mutableListOf<File>()
        val obbs = mutableListOf<Pair<File, String>>()
        val names = mutableMapOf<File, String>() // staged file -> original name, to spot the base APK

        uris.forEachIndexed { i, uri ->
            val raw = File(dir, "picked_$i.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                raw.outputStream().use { input.copyTo(it) }
            } ?: error("Can't read ${displayName(uri)}")

            val zip = runCatching { ZipFile(raw) }.getOrElse {
                raw.delete()
                error("${displayName(uri)} is not an APK or APK bundle")
            }
            zip.use { z ->
                if (z.getEntry("AndroidManifest.xml") != null) {
                    // A plain APK (or a single split).
                    val f = File(dir, "${apks.size}.apk")
                    raw.renameTo(f)
                    apks += f
                    names[f] = displayName(uri)
                } else {
                    // Bundle: take every .apk inside, plus XAPK OBB files.
                    val obbRe = Regex("^Android/obb/[A-Za-z0-9._]+/[A-Za-z0-9._-]+\\.obb$")
                    z.entries().asSequence().filter { !it.isDirectory }.forEach { e ->
                        when {
                            e.name.endsWith(".apk", true) -> {
                                val f = File(dir, "${apks.size}.apk")
                                z.getInputStream(e).use { input -> f.outputStream().use { input.copyTo(it) } }
                                apks += f
                                names[f] = e.name.substringAfterLast('/')
                            }
                            obbRe.matches(e.name) -> {
                                val f = File(dir, "obb_${obbs.size}.obb")
                                z.getInputStream(e).use { input -> f.outputStream().use { input.copyTo(it) } }
                                obbs += f to e.name
                            }
                        }
                    }
                }
            }
            raw.delete()
        }
        require(apks.isNotEmpty()) { "No APK found in the selected file(s)" }

        // Base APK: likely names first ("base.apk", "base-master.apk"), never config/split
        // files if avoidable, then largest; it must parse as a full package.
        fun rank(f: File): Int {
            val n = names[f].orEmpty().lowercase()
            return when {
                n == "base.apk" || n.endsWith("base-master.apk") -> 0
                n.startsWith("config.") || n.startsWith("split_") || "-config." in n || n.contains("_config.") -> 2
                else -> 1
            }
        }
        val (baseFile, info) = apks.sortedWith(compareBy<File>(::rank).thenByDescending { it.length() })
            .firstNotNullOfOrNull { f -> archiveInfo(f)?.let { f to it } }
            ?: error("Couldn't read the app info (corrupt or unsupported file)")
        val pkg = info.packageName
        require(apks.all { f -> archiveInfo(f)?.packageName?.let { it == pkg } ?: true }) {
            "The selected files belong to different apps"
        }

        info.applicationInfo?.apply { sourceDir = baseFile.path; publicSourceDir = baseFile.path }
        val label = info.applicationInfo?.loadLabel(pm)?.toString() ?: pkg
        val installed = runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()

        InstallPlan(
            apks = apks,
            obbs = obbs.filter { (_, path) -> path.startsWith("Android/obb/$pkg/") },
            pkg = pkg,
            label = label,
            versionName = info.versionName,
            versionCode = info.versionCodeCompat(),
            installedVersionCode = installed?.versionCodeCompat(),
            installedVersionName = installed?.versionName,
        )
    }

    @Suppress("DEPRECATION")
    private fun archiveInfo(f: File): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(f.path, PackageManager.PackageInfoFlags.of(0))
        } else {
            pm.getPackageArchiveInfo(f.path, 0)
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun PackageInfo.versionCodeCompat(): Long =
        if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

    private fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "file"

    suspend fun install(plan: InstallPlan, allowDowngrade: Boolean, grantAll: Boolean): ActionResult =
        ActivityLog.record(installRaw(plan, allowDowngrade, grantAll))

    private suspend fun installRaw(plan: InstallPlan, allowDowngrade: Boolean, grantAll: Boolean): ActionResult {
        val label = "${plan.kind} ${plan.label} ${plan.versionName ?: ""}".trim()
        val flags = buildString {
            append("-r")
            if (allowDowngrade) append(" -d")
            if (grantAll) append(" -g")
        }
        val script = buildString {
            append("SID=\$(pm install-create $flags --user $userId -S ${plan.totalSize} | sed -n 's/.*\\[\\([0-9]*\\)\\].*/\\1/p'); ")
            append("[ -n \"\$SID\" ] || { echo 'Failure [could not create install session]'; exit 1; }; ")
            plan.apks.forEachIndexed { i, f ->
                // Stream the file through stdin: on Android 14+/HyperOS, system_server may not open
                // files on shared storage itself (SELinux "fuse" denial), but the shell can read them.
                append("cat '${f.path}' | pm install-write -S ${f.length()} \$SID $i.apk - || { pm install-abandon \$SID; exit 1; }; ")
            }
            append("pm install-commit \$SID")
        }
        val r = ShizukuShell.exec(script)
        val out = r.output
        if (!r.ok || !out.contains("Success")) {
            return ActionResult(plan.pkg, label, false, explain(out.ifBlank { "exit ${r.exitCode}" }))
        }

        // XAPK game data
        val obbErrors = plan.obbs.mapNotNull { (f, rel) ->
            val dst = "/sdcard/$rel"
            val c = ShizukuShell.exec("mkdir -p '${dst.substringBeforeLast('/')}' && cp '${f.path}' '$dst'")
            if (c.ok) null else "OBB ${rel.substringAfterLast('/')}: ${c.output}"
        }
        cleanup()
        val msg = buildString {
            append("Installed ${plan.versionName ?: ""}".trim())
            if (plan.apks.size > 1) append(" (${plan.apks.size} splits)")
            if (plan.obbs.isNotEmpty()) append(", ${plan.obbs.size - obbErrors.size}/${plan.obbs.size} OBB copied")
            obbErrors.forEach { append("\n").append(it) }
        }
        return ActionResult(plan.pkg, label, obbErrors.isEmpty(), msg)
    }

    /** Adds a hint for the errors people hit most on Xiaomi phones. */
    private fun explain(out: String): String {
        val hint = when {
            "INSTALL_FAILED_USER_RESTRICTED" in out ->
                "Turn on \"Install via USB\" in Developer options (needs a SIM and Xiaomi account), then retry."
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in out ->
                "The installed app is signed with a different key. Uninstall it first (its data will be lost)."
            "INSTALL_FAILED_VERSION_DOWNGRADE" in out ->
                "This is an older version. Tick \"Allow downgrade\" and retry."
            "INSTALL_FAILED_INSUFFICIENT_STORAGE" in out -> "Not enough free storage."
            "INSTALL_FAILED_NO_MATCHING_ABIS" in out -> "This APK isn't built for your phone's CPU."
            "INSTALL_FAILED_OLDER_SDK" in out -> "This app needs a newer Android version."
            "INSTALL_FAILED_MISSING_SPLIT" in out -> "A required split APK is missing. Select the whole bundle."
            "No such file" in out || "Permission denied" in out ->
                "Shizuku couldn't read the staged file. Restart Shizuku and retry."
            else -> null
        }
        val line = out.lineSequence().firstOrNull { "Failure" in it || "Error" in it } ?: out.lines().last()
        return if (hint != null) "$line\n$hint" else line
    }
}
