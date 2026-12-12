package io.github.bortokox.xiaomiutilitytool.translate

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.bortokox.xiaomiutilitytool.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Posts a translated copy of notifications that contain Chinese. Tapping the copy opens the
 * same screen as the original. Optionally the Chinese original is dismissed.
 * Translation is offline (ML Kit + phrasebook) and only runs once the language model is on the phone.
 */
class NotificationTranslatorService : NotificationListenerService() {

    companion object {
        private const val CHANNEL = "translated"
        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected

        private fun prefs(c: Context) = c.getSharedPreferences("translate", Context.MODE_PRIVATE)
        fun hideOriginal(c: Context) = prefs(c).getBoolean("notif_hide_original", false)
        fun setHideOriginal(c: Context, on: Boolean) = prefs(c).edit().putBoolean("notif_hide_original", on).apply()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    /** original key -> text we last translated, to skip unchanged updates */
    private val lastText = HashMap<String, String>()
    @Volatile private var modelReady = false

    private val nm get() = getSystemService(NotificationManager::class.java)

    override fun onListenerConnected() {
        _connected.value = true
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.nt_channel), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.nt_channel_desc)
            }
        )
        scope.launch { modelReady = runCatching { TranslationEngine.modelReady() }.getOrDefault(false) }
    }

    override fun onListenerDisconnected() {
        _connected.value = false
    }

    override fun onDestroy() {
        _connected.value = false
        scope.cancel()
        super.onDestroy()
    }

    private fun idFor(key: String) = key.hashCode()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return     // music, downloads, calls…
        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (!Cjk.has(title) && !Cjk.has(text)) return
        val sig = "$title\n$text"

        scope.launch {
            lock.withLock {
                if (lastText[sbn.key] == sig) return@launch
                if (!modelReady) modelReady = runCatching { TranslationEngine.modelReady() }.getOrDefault(false)
                if (!modelReady) return@launch
                val (t1, t2) = runCatching { TranslationEngine.translateTexts(listOf(title, text)) }.getOrNull() ?: return@launch
                if (t1 == null && t2 == null) return@launch
                lastText[sbn.key] = sig
                if (lastText.size > 200) lastText.keys.take(50).forEach(lastText::remove)
                post(sbn, t1 ?: title, t2 ?: text)
            }
        }
    }

    private fun post(sbn: StatusBarNotification, title: String, text: String) {
        @Suppress("DEPRECATION")
        val appLabel = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrNull() ?: sbn.packageName

        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_translate)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSubText(appLabel)
            .setWhen(sbn.notification.`when`)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setGroup("translated:${sbn.packageName}")
        sbn.notification.contentIntent?.let(b::setContentIntent)
        runCatching { nm.notify(sbn.key, idFor(sbn.key), b.build()) }
        if (hideOriginal(this)) runCatching { cancelNotification(sbn.key) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        // The original was dismissed by the user or the app: drop the copy too,
        // unless we removed the original ourselves.
        if (!hideOriginal(this)) {
            runCatching { nm.cancel(sbn.key, idFor(sbn.key)) }
            scope.launch { lock.withLock { lastText.remove(sbn.key) } }
        }
    }
}
