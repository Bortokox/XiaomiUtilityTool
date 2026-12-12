package io.github.bortokox.xiaomiutilitytool.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Writes the update snapshot ([UpdateWatch]) as a backup file to a folder the user picked,
 * on a schedule. Works without Shizuku: the snapshot is refreshed every time the app loads its
 * app list, so a backup holds the state from the last time the app was used.
 */
class AutoBackup(private val context: Context) {
    private val prefs = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    var folder: Uri?
        get() = prefs.getString("folder", null)?.let(Uri::parse)
        set(v) = prefs.edit().putString("folder", v?.toString()).apply()

    /** Days between backups: 1 or 7. */
    var intervalDays: Int
        get() = prefs.getInt("interval", 7)
        set(v) = prefs.edit().putInt("interval", v).apply()

    /** How many automatic backups to keep in the folder. */
    var keep: Int
        get() = prefs.getInt("keep", 5)
        set(v) = prefs.edit().putInt("keep", v).apply()

    val lastTime: Long get() = prefs.getLong("last_time", 0)
    val lastStatus: String? get() = prefs.getString("last_status", null)
    val lastOk: Boolean get() = prefs.getBoolean("last_ok", false)

    /** Display name of the chosen folder. */
    fun folderName(): String? = folder?.let { tree ->
        runCatching {
            val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: tree.lastPathSegment?.substringAfterLast(':')
    }

    fun chooseFolder(tree: Uri) {
        runCatching {
            folder?.takeIf { it != tree }?.let {
                context.contentResolver.releasePersistableUriPermission(it, RW)
            }
        }
        context.contentResolver.takePersistableUriPermission(tree, RW)
        folder = tree
    }

    /** (Re)schedules or cancels the periodic work to match the settings. */
    fun schedule() {
        val wm = WorkManager.getInstance(context)
        if (!enabled || folder == null) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(intervalDays.toLong(), TimeUnit.DAYS)
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /** Writes one backup now; returns the file name. */
    suspend fun runNow(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val tree = folder ?: error(str(R.string.ab_no_folder))
            val snap = UpdateWatch(context).snapshot() ?: error(str(R.string.upd_no_snapshot))
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val name = PREFIX + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"
            val doc = DocumentsContract.createDocument(context.contentResolver, parent, "application/json", name)
                ?: error(str(R.string.ab_cant_create))
            context.contentResolver.openOutputStream(doc, "wt")!!.use { it.write(snap.toJson().toByteArray()) }
            prune(tree)
            name
        }.also { r ->
            prefs.edit()
                .putLong("last_time", System.currentTimeMillis())
                .putBoolean("last_ok", r.isSuccess)
                .putString("last_status", r.getOrElse { it.message ?: it.toString() })
                .apply()
        }
    }

    /** Deletes the oldest automatic backups beyond [keep]. Other files are never touched. */
    private fun prune(tree: Uri) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val found = ArrayList<Pair<String, String>>() // name, documentId
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0) ?: continue
                if (n.startsWith(PREFIX) && n.endsWith(".json")) found += n to c.getString(1)
            }
        }
        // Names sort by date: newest last.
        found.sortedBy { it.first }.dropLast(keep.coerceAtLeast(1)).forEach { (_, id) ->
            runCatching {
                DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, id))
            }
        }
    }

    companion object {
        const val PREFIX = "xiaomi-utility-tool-auto-"
        private const val WORK = "auto_backup"
        private const val RW = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ab = AutoBackup(applicationContext)
        if (!ab.enabled) return Result.success()
        ab.runNow()
        // A failed write is recorded and shown in the app; retrying wouldn't fix a missing folder.
        return Result.success()
    }
}
