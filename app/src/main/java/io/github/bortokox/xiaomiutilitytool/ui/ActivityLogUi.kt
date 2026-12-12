package io.github.bortokox.xiaomiutilitytool.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.ActivityLog
import io.github.bortokox.xiaomiutilitytool.data.ActivityUndo
import io.github.bortokox.xiaomiutilitytool.data.LogEntry
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuState
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date

/** Full-screen list of everything the app changed, newest first, with Undo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityLogDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val revision by ActivityLog.revision.collectAsState()
    val shizuku by ShizukuShell.state.collectAsState()
    var failedOnly by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<Long?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val undo = remember { ActivityUndo(ctx.applicationContext) }
    val entries = remember(revision, failedOnly) {
        ActivityLog.entries().asReversed().filter { !failedOnly || !it.ok }
    }
    val labels = remember { HashMap<String, String>() }
    fun appName(pkg: String) = labels.getOrPut(pkg) {
        runCatching { ctx.packageManager.getApplicationInfo(pkg, 0).loadLabel(ctx.packageManager).toString() }
            .getOrNull()?.takeIf { it != pkg } ?: pkg
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(str(R.string.log_title)) },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, str(R.string.close)) }
                        },
                        actions = {
                            IconButton(onClick = { copyLog(ctx, entries) }, enabled = entries.isNotEmpty()) {
                                Icon(Icons.Default.ContentCopy, str(R.string.log_copy))
                            }
                            IconButton(onClick = { confirmClear = true }, enabled = entries.isNotEmpty()) {
                                Icon(Icons.Default.DeleteSweep, str(R.string.log_clear))
                            }
                        },
                    )
                },
            ) { pad ->
                Column(Modifier.padding(pad).fillMaxSize()) {
                    if (busy != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !failedOnly, onClick = { failedOnly = false }, label = { Text(str(R.string.log_all)) })
                        FilterChip(selected = failedOnly, onClick = { failedOnly = true }, label = { Text(str(R.string.log_failed)) })
                    }
                    if (entries.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(str(R.string.log_empty), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val grouped = entries.groupBy { dayStart(it.time) }
                        LazyColumn(contentPadding = PaddingValues(12.dp)) {
                            grouped.forEach { (day, list) ->
                                item(key = "d$day") {
                                    Text(dayLabel(ctx, day), style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                                }
                                items(list, key = { it.id }) { e ->
                                    LogRow(
                                        e, appName(e.pkg),
                                        canUndo = e.canUndo && shizuku == ShizukuState.READY && busy == null,
                                    ) {
                                        busy = e.id
                                        scope.launch {
                                            val r = undo.undo(e)
                                            busy = null
                                            Toast.makeText(
                                                ctx,
                                                if (r.ok) str(R.string.log_undone) else str(R.string.log_undo_failed, r.message),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(str(R.string.log_clear_title)) },
            text = { Text(str(R.string.log_clear_text)) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; ActivityLog.clear() }) { Text(str(R.string.log_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(str(R.string.cancel)) } },
        )
    }
}

@Composable
private fun LogRow(e: LogEntry, app: String, canUndo: Boolean, onUndo: () -> Unit) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (e.ok) Icons.Default.CheckCircle else Icons.Default.Error, null,
            tint = when {
                !e.ok -> MaterialTheme.colorScheme.error
                e.undone -> Color.Gray
                else -> Color(0xFF2E7D32)
            },
            modifier = Modifier.size(18.dp).padding(top = 2.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.label, style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (e.undone) TextDecoration.LineThrough else null,
            )
            Text(
                "${DateFormat.getTimeFormat(ctx).format(Date(e.time))} · $app",
                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontFamily = if (app == e.pkg) FontFamily.Monospace else null,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (e.undone) {
                Text(str(R.string.log_was_undone), style = MaterialTheme.typography.labelSmall, color = Color.Gray)
            } else if (!e.ok || e.message.length < 120) {
                Text(e.message, style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    color = if (e.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
            }
        }
        if (canUndo) {
            OutlinedButton(onClick = onUndo, contentPadding = PaddingValues(horizontal = 10.dp)) {
                Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(str(R.string.log_undo))
            }
        }
    }
}

private fun dayStart(t: Long): Long = Calendar.getInstance().apply {
    timeInMillis = t
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun dayLabel(ctx: Context, day: Long): String = when {
    DateUtils.isToday(day) -> str(R.string.log_today)
    DateUtils.isToday(day + DateUtils.DAY_IN_MILLIS) -> str(R.string.log_yesterday)
    else -> DateUtils.formatDateTime(ctx, day, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_YEAR)
}

private fun copyLog(ctx: Context, entries: List<LogEntry>) {
    val text = entries.joinToString("\n") { e ->
        val time = DateFormat.format("yyyy-MM-dd HH:mm", e.time)
        val state = when {
            e.undone -> "UNDONE"
            e.ok -> "OK"
            else -> "FAIL"
        }
        "$time  $state  ${e.pkg}  ${e.label}  ${e.message.replace('\n', ' ')}"
    }
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("activity log", text))
    Toast.makeText(ctx, str(R.string.log_copied), Toast.LENGTH_SHORT).show()
}
