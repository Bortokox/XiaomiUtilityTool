package io.github.bortokox.xiaomiutilitytool.receiver

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import io.github.bortokox.xiaomiutilitytool.MainActivity
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.UpdateWatch

/** After the first boot on a new system build, reminds the user to re-apply their changes. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val watch = UpdateWatch(context)
        if (!watch.notify || !watch.updated() || watch.notifiedFor == watch.currentBuild) return
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.upd_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            ID,
            android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_update)
                .setContentTitle(context.getString(R.string.upd_notif_title))
                .setContentText(context.getString(R.string.upd_notif_text, Build.DISPLAY))
                .setStyle(android.app.Notification.BigTextStyle().bigText(context.getString(R.string.upd_notif_text, Build.DISPLAY)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        watch.notifiedFor = watch.currentBuild
    }

    private companion object {
        const val CHANNEL = "system_update"
        const val ID = 4201
    }
}
