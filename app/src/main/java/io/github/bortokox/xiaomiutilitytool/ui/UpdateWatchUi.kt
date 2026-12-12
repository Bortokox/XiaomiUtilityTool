package io.github.bortokox.xiaomiutilitytool.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.util.str

/** Tools card: the snapshot of the user's changes and the after-update reminder. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UpdateWatchCard(ui: UiState, vm: MainViewModel) {
    val ctx = LocalContext.current
    fun granted() = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    var canNotify by remember { mutableStateOf(granted()) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    Section(str(R.string.upd_title), str(R.string.upd_desc)) {
        val b = ui.snapshot
        Text(str(R.string.upd_build, Build.DISPLAY), style = MaterialTheme.typography.bodySmall)
        if (b == null) {
            Text(str(R.string.upd_no_snapshot), style = MaterialTheme.typography.bodySmall)
        } else {
            Text(
                str(R.string.upd_snapshot, b.created.replace('T', ' '), b.removed.size, b.disabled.size, b.power.size,
                    b.languages.size, b.settings.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(6.dp))
        Button(onClick = vm::checkSnapshot, enabled = !ui.running && b != null) { Text(str(R.string.upd_check)) }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(str(R.string.upd_notify), Modifier.weight(1f))
            Switch(checked = ui.notifyUpdates, onCheckedChange = {
                vm.setNotifyUpdates(it)
                if (it && !granted()) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
        if (ui.notifyUpdates) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!canNotify) {
                    OutlinedButton(onClick = { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                        Text(str(R.string.upd_allow_notif))
                    }
                }
                OutlinedButton(onClick = vm::allowOwnAutostart, enabled = !ui.running) { Text(str(R.string.upd_autostart)) }
            }
            Text(str(R.string.upd_autostart_note), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
