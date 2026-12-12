package io.github.bortokox.xiaomiutilitytool.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.AppStatus
import io.github.bortokox.xiaomiutilitytool.data.AppChoice
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuState
import io.github.bortokox.xiaomiutilitytool.translate.TranslationEngine
import io.github.bortokox.xiaomiutilitytool.util.str

@Composable
fun TranslateScreen(ui: UiState, main: MainViewModel, shizuku: ShizukuState) {
    val vm: TranslateViewModel = viewModel()
    val s by vm.state.collectAsState()
    val target by vm.target.collectAsState()
    val running by vm.serviceRunning.collectAsState()
    val notifOn by vm.notifConnected.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        LanguageCard(s, target, vm)
        ScreenCard(s, running, vm)
        NotificationCard(s, notifOn, vm)
        ApkCard(ui, s, target, vm, main, shizuku)
        Spacer(Modifier.size(24.dp))
    }

    s.lastResult?.let { r ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text(str(R.string.ok)) } },
            title = { Text(r.action.ifBlank { r.pkg }) },
            text = {
                Text(
                    (if (r.ok) "✓ " else "✗ ") + r.message,
                    color = if (r.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
            },
        )
    }
    s.message?.takeIf { s.lastResult == null }?.let { m ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text(str(R.string.ok)) } },
            text = { Text(m) },
        )
    }
}

@Composable
private fun LanguageCard(s: TranslateState, target: String, vm: TranslateViewModel) {
    Section(str(R.string.tr_lang_title), str(R.string.tr_lang_desc)) {
        Picker(
            str(R.string.tr_translate_to),
            TranslationEngine.displayName(target),
            TranslationEngine.targets.map { AppChoice(it, TranslationEngine.displayName(it)) },
        ) { vm.setTarget(it.pkg) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (s.modelReady) {
                    null -> "…"
                    true -> str(R.string.tr_model_ready)
                    false -> str(R.string.tr_model_missing)
                },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
            )
            if (s.modelBusy) CircularProgressIndicator(Modifier.size(20.dp))
            else if (s.modelReady == false) TextButton(onClick = vm::downloadModel) { Text(str(R.string.update_download)) }
            else if (s.modelReady == true) TextButton(onClick = vm::deleteModels) { Text(str(R.string.tr_delete_models)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(str(R.string.tr_phrasebook, s.phrases), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = vm::refreshPhrasebook) { Text(str(R.string.tools_update_list)) }
        }
    }
}

@Composable
private fun ScreenCard(s: TranslateState, running: Boolean, vm: TranslateViewModel) {
    Section(str(R.string.tr_screen_title), str(R.string.tr_screen_desc)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                str(if (running) R.string.tr_screen_on else R.string.tr_screen_off),
                Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
                color = if (running) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (running) OutlinedButton(onClick = { vm.setService(false) }) { Text(str(R.string.tr_turn_off)) }
            else Button(onClick = { vm.setService(true) }) { Text(str(R.string.tr_turn_on)) }
        }
        Row(Modifier.fillMaxWidth().clickable { vm.setBubble(!s.bubble) }, verticalAlignment = Alignment.CenterVertically) {
            Text(str(R.string.tr_bubble_switch), Modifier.weight(1f))
            Switch(checked = s.bubble, onCheckedChange = vm::setBubble)
        }
        TextButton(onClick = vm::openAccessibilitySettings) { Text(str(R.string.tr_open_a11y)) }
        Text(str(R.string.tr_screen_notes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NotificationCard(s: TranslateState, on: Boolean, vm: TranslateViewModel) {
    Section(str(R.string.nt_title), str(R.string.nt_desc)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                str(if (on) R.string.tr_screen_on else R.string.tr_screen_off),
                Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
                color = if (on) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (on) OutlinedButton(onClick = { vm.setNotificationTranslator(false) }) { Text(str(R.string.tr_turn_off)) }
            else Button(onClick = { vm.setNotificationTranslator(true) }) { Text(str(R.string.tr_turn_on)) }
        }
        Row(Modifier.fillMaxWidth().clickable { vm.setHideOriginal(!s.notifHideOriginal) }, verticalAlignment = Alignment.CenterVertically) {
            Text(str(R.string.nt_hide_original), Modifier.weight(1f))
            Switch(checked = s.notifHideOriginal, onCheckedChange = vm::setHideOriginal)
        }
        TextButton(onClick = vm::openNotificationAccessSettings) { Text(str(R.string.nt_open_settings)) }
        Text(str(R.string.nt_notes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ApkCard(ui: UiState, s: TranslateState, target: String, vm: TranslateViewModel, main: MainViewModel, shizuku: ShizukuState) {
    var choose by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.pickFiles(uris)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let(vm::export)
    }

    Section(str(R.string.tr_apk_title), str(R.string.tr_apk_desc)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Row(Modifier.padding(10.dp)) {
                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(str(R.string.tr_apk_warning), style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.size(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { choose = true }, enabled = !s.busy) { Text(str(R.string.tr_choose_app)) }
            OutlinedButton(onClick = { files.launch(arrayOf("*/*")) }, enabled = !s.busy) { Text(str(R.string.tr_choose_file)) }
        }

        s.source?.let { src ->
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("${src.label} ${src.versionName ?: ""}".trim(), fontWeight = FontWeight.Medium)
            Text(src.pkg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            if (src.apks.size > 1) Text(str(R.string.install_splits, src.apks.size).removePrefix(" · "), style = MaterialTheme.typography.bodySmall)
            s.analysis?.let { a ->
                Text(
                    if (a.chinese.isEmpty()) str(R.string.tr_analysis_none) else str(R.string.tr_analysis, a.chinese.size, a.total),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (s.busy) {
            Spacer(Modifier.size(6.dp))
            val p = s.progress
            if (p != null && p.second > 1) {
                LinearProgressIndicator(progress = { p.first.toFloat() / p.second }, modifier = Modifier.fillMaxWidth())
                Text(str(R.string.tr_progress, p.first, p.second), style = MaterialTheme.typography.labelSmall)
            } else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val a = s.analysis
        if (s.source != null && a != null && a.chinese.isNotEmpty() && s.result == null) {
            Spacer(Modifier.size(6.dp))
            Button(onClick = vm::translate, enabled = !s.busy) {
                Text(str(R.string.tr_translate_btn, TranslationEngine.displayName(target)))
            }
        }
        s.result?.let { r ->
            Spacer(Modifier.size(6.dp))
            Text(str(R.string.tr_done, r.replaced), color = Color(0xFF2E7D32))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { confirm = true }, enabled = !s.busy && shizuku == ShizukuState.READY) { Text(str(R.string.install)) }
                OutlinedButton(onClick = { save.launch(vm.exportName()) }, enabled = !s.busy) { Text(str(R.string.tr_save)) }
            }
        }

        if (s.originals.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(str(R.string.tr_originals), fontWeight = FontWeight.Medium)
            s.originals.forEach { (pkg, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label)
                        Text(pkg, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    }
                    TextButton(onClick = { vm.restore(pkg) { main.reload() } }, enabled = !s.busy && shizuku == ShizukuState.READY) {
                        Text(str(R.string.tr_restore))
                    }
                    TextButton(onClick = { vm.forget(pkg) }, enabled = !s.busy) { Text(str(R.string.tr_forget)) }
                }
            }
        }
    }

    if (choose) {
        AppChooser(ui.apps.filter { !it.isSystem && it.status == AppStatus.INSTALLED }, onPick = { choose = false; vm.pickInstalled(it) }) {
            choose = false
        }
    }
    if (confirm) {
        val r = s.result
        val installed = r != null && ui.apps.any { it.pkg == r.source.pkg && it.status == AppStatus.INSTALLED }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(str(R.string.tr_install_title, r?.source?.label ?: "")) },
            text = { Text(str(if (installed) R.string.tr_install_replace else R.string.tr_install_new)) },
            confirmButton = {
                Button(
                    onClick = { confirm = false; vm.install { main.reload() } },
                    colors = if (installed) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
                ) { Text(str(R.string.install)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(str(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AppChooser(apps: List<AppItem>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
        title = { Text(str(R.string.tr_choose_app)) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text(str(R.string.search_hint)) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.size(6.dp))
                val shown = apps.filter { q.isBlank() || it.label.contains(q, true) || it.pkg.contains(q, true) }.sortedBy { it.label.lowercase() }
                if (shown.isEmpty()) Text(str(R.string.empty_match), style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
                    items(shown, key = { it.pkg }) { a ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(a.pkg) }.padding(vertical = 8.dp)) {
                            Text(a.label)
                            Text(a.pkg, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        },
    )
}
