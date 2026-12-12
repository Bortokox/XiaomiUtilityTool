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
import kotlinx.coroutines.launch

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

/** Tools card: scheduled backups of the snapshot to a folder the user picked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutoBackupCard(ui: UiState, vm: MainViewModel) {
    val ctx = LocalContext.current
    val ab = remember { io.github.bortokox.xiaomiutilitytool.data.AutoBackup(ctx.applicationContext) }
    var tick by remember { mutableStateOf(0) }
    var working by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ab.chooseFolder(uri) }
            if (!ab.enabled) ab.enabled = true
            ab.schedule()
        }
        tick++
    }
    // read after tick so changes show up
    val t = tick
    val folderName = remember(t) { ab.folderName() }

    Section(str(R.string.ab_title), str(R.string.ab_desc)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(str(R.string.ab_enable), Modifier.weight(1f))
            Switch(checked = ab.enabled && ab.folder != null, onCheckedChange = { on ->
                if (on && ab.folder == null) {
                    pickFolder.launch(null)
                } else {
                    ab.enabled = on
                    ab.schedule()
                    tick++
                }
            })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                str(R.string.ab_folder, folderName ?: str(R.string.ab_folder_none)),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.TextButton(onClick = { pickFolder.launch(null) }) { Text(str(R.string.ab_choose)) }
        }
        Text(str(R.string.ab_every), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1 to R.string.ab_daily, 7 to R.string.ab_weekly).forEach { (d, l) ->
                androidx.compose.material3.FilterChip(
                    selected = ab.intervalDays == d,
                    onClick = { ab.intervalDays = d; ab.schedule(); tick++ },
                    label = { Text(str(l)) },
                )
            }
        }
        Text(str(R.string.ab_keep), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(3, 5, 10).forEach { n ->
                androidx.compose.material3.FilterChip(
                    selected = ab.keep == n, onClick = { ab.keep = n; tick++ }, label = { Text(n.toString()) },
                )
            }
        }
        if (ab.lastTime > 0) {
            val whenText = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                .format(java.util.Date(ab.lastTime))
            Text(
                str(if (ab.lastOk) R.string.ab_last_ok else R.string.ab_last_failed, whenText, ab.lastStatus.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = if (ab.lastOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.size(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    working = true
                    scope.launch { ab.runNow(); working = false; tick++ }
                },
                enabled = !working && ab.folder != null && ui.snapshot != null,
            ) { Text(str(R.string.ab_now)) }
            OutlinedButton(onClick = vm::allowOwnBackground, enabled = !ui.running) { Text(str(R.string.ab_allow_bg)) }
        }
        Text(str(R.string.ab_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
