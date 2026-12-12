package io.github.bortokox.xiaomiutilitytool.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bortokox.xiaomiutilitytool.data.Action
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.AppStatus
import io.github.bortokox.xiaomiutilitytool.data.Safety
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val shizuku by vm.shizuku.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var menuOpen by remember { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<Action?>(null) }
    var showPowerDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showPermDialog by remember { mutableStateOf(false) }
    val installLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) vm.prepareInstall(uris) }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.writeBackup(uri) }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.readBackup(uri) }

    val visible = remember(ui) { vm.visible(ui) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Xiaomi Utility Tool")
                        if (shizuku == ShizukuState.READY) {
                            Text(
                                "Shizuku ${ShizukuShell.backend()} · ${ShizukuShell.backendName} · user ${vm.repo.userId}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { vm.reload() }, enabled = shizuku == ShizukuState.READY) {
                        Icon(Icons.Default.Refresh, "Refresh")
                    }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Install APK / APKS / XAPK…") },
                            enabled = !ui.running,
                            onClick = { menuOpen = false; installLauncher.launch(arrayOf("*/*")) },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Back up app list…") },
                            enabled = shizuku == ShizukuState.READY && !ui.running && ui.apps.isNotEmpty(),
                            onClick = { menuOpen = false; backupLauncher.launch(vm.backupFileName()) },
                        )
                        DropdownMenuItem(
                            text = { Text("Restore app list…") },
                            enabled = shizuku == ShizukuState.READY && !ui.running && ui.apps.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                restoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Copy ADB restore script") },
                            onClick = {
                                menuOpen = false
                                copy(ctx, vm.restoreScriptForRemoved())
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Help & safety") },
                            onClick = { menuOpen = false; showHelp = true },
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (ui.selected.isNotEmpty() && shizuku == ShizukuState.READY) {
                SelectionBar(
                    count = ui.selected.size,
                    tab = ui.tab,
                    enabled = !ui.running,
                    onClear = vm::clearSelection,
                    onAction = { pendingAction = it },
                    onConfigure = {
                        when (ui.tab) {
                            Tab.LANGUAGE -> showLanguageDialog = true
                            Tab.PERMS -> showPermDialog = true
                            else -> showPowerDialog = true
                        }
                    },
                )
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (shizuku != ShizukuState.READY) {
                ShizukuSetup(shizuku, ctx) { showHelp = true }
            } else {
                Column(Modifier.fillMaxSize()) {
                    ScrollableTabRow(selectedTabIndex = ui.tab.ordinal, edgePadding = 8.dp) {
                        Tab.entries.forEach { t ->
                            val count = when (t) {
                                Tab.REMOVED -> ui.apps.count { it.status != AppStatus.INSTALLED || it.suspended }
                                Tab.BLOAT -> ui.apps.count { it.bloat != null && it.status == AppStatus.INSTALLED }
                                Tab.ALL, Tab.POWER, Tab.LANGUAGE, Tab.PERMS, Tab.TOOLS -> null
                            }
                            Tab(
                                selected = ui.tab == t,
                                onClick = { vm.setTab(t) },
                                text = { Text(if (count != null) "${t.title} ($count)" else t.title) },
                            )
                        }
                    }
                    if (ui.tab != Tab.TOOLS) Filters(ui, vm, visible)
                    if (ui.running && ui.progress != null && ui.progress!!.second > 0) {
                        val (done, total) = ui.progress!!
                        LinearProgressIndicator(
                            progress = { done.toFloat() / total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (ui.running) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    when {
                        ui.tab == Tab.TOOLS -> ToolsScreen(ui, vm)
                        ui.loading && ui.apps.isEmpty() -> Centered { CircularProgressIndicator() }
                        ui.error != null -> Centered {
                            Text("Error: ${ui.error}", color = MaterialTheme.colorScheme.error)
                        }
                        visible.isEmpty() -> Centered {
                            Text(
                                when (ui.tab) {
                                    Tab.BLOAT -> "Nothing left to debloat for the selected safety levels."
                                    Tab.REMOVED -> "No removed or disabled apps."
                                    Tab.ALL, Tab.POWER, Tab.LANGUAGE, Tab.PERMS, Tab.TOOLS -> "No apps match."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        ui.tab == Tab.LANGUAGE && !vm.langRepo.supported -> Centered {
                            Text("Per-app language needs Android 13 or newer (MIUI 14 / HyperOS).")
                        }
                        ui.tab == Tab.PERMS -> Column(Modifier.fillMaxSize()) {
                            if (ui.permsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(visible, key = { it.pkg }) { app ->
                                    PermRow(app, ui.perms[app.pkg], app.pkg in ui.selected) { vm.toggle(app.pkg) }
                                    HorizontalDivider()
                                }
                            }
                        }
                        ui.tab == Tab.LANGUAGE -> Column(Modifier.fillMaxSize()) {
                            if (ui.langLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(visible, key = { it.pkg }) { app ->
                                    LanguageRow(app, ui.appLocales[app.pkg], app.pkg in ui.selected) { vm.toggle(app.pkg) }
                                    HorizontalDivider()
                                }
                            }
                        }
                        ui.tab == Tab.POWER -> Column(Modifier.fillMaxSize()) {
                            if (ui.powerLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(visible, key = { it.pkg }) { app ->
                                    PowerRow(app, ui.power[app.pkg], app.pkg in ui.selected) { vm.toggle(app.pkg) }
                                    HorizontalDivider()
                                }
                            }
                        }
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(visible, key = { it.pkg }) { app ->
                                AppRow(app, app.pkg in ui.selected) { vm.toggle(app.pkg) }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    pendingAction?.let { action ->
        val targets = ui.apps.filter { it.pkg in ui.selected }
        ConfirmDialog(
            action = action,
            targets = targets,
            onConfirm = { pendingAction = null; vm.run(action) },
            onDismiss = { pendingAction = null },
        )
    }

    ui.lastResults?.let { results ->
        AlertDialog(
            onDismissRequest = vm::dismissResults,
            confirmButton = { TextButton(onClick = vm::dismissResults) { Text("OK") } },
            title = {
                val ok = results.count { it.ok }
                Text("$ok of ${results.size} succeeded")
            },
            text = {
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                    results.forEach { r ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Icon(
                                if (r.ok) Icons.Default.CheckCircle else Icons.Default.Error,
                                null,
                                tint = if (r.ok) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(r.pkg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                Text(r.message, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
        )
    }

    if (showPermDialog) {
        PermDialog(
            count = ui.selected.size,
            onApply = { c -> showPermDialog = false; vm.runPerms(c) },
            onDismiss = { showPermDialog = false },
        )
    }

    ui.installPlan?.let { plan ->
        InstallDialog(
            plan = plan,
            canInstall = shizuku == ShizukuState.READY,
            onInstall = { d, g -> vm.runInstall(plan, d, g) },
            onDismiss = vm::cancelInstall,
        )
    }

    if (showLanguageDialog) {
        LanguageDialog(
            pkgs = ui.selected.toList(),
            repo = vm.langRepo,
            onApply = { tag -> showLanguageDialog = false; vm.runSetLanguage(tag) },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showPowerDialog) {
        PowerDialog(
            count = ui.selected.size,
            onApply = { opts, enable -> showPowerDialog = false; vm.runPower(opts, enable) },
            onDismiss = { showPowerDialog = false },
        )
    }

    ui.restorePlan?.let { plan ->
        RestoreDialog(
            plan = plan,
            onRestore = { r, d, p, l -> vm.runRestore(plan, r, d, p, l) },
            onDismiss = vm::dismissRestore,
        )
    }

    ui.update?.let { u ->
        AlertDialog(
            onDismissRequest = vm::dismissUpdate,
            title = { Text("Update available: ${u.version}") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("You have ${io.github.bortokox.xiaomiutilitytool.BuildConfig.VERSION_NAME}.")
                    if (u.notes.isNotBlank()) {
                        Spacer(Modifier.size(8.dp))
                        Text(u.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.dismissUpdate()
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl ?: u.pageUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text(if (u.apkUrl != null) "Download" else "Open release") }
            },
            dismissButton = { TextButton(onClick = vm::dismissUpdate) { Text("Later") } },
        )
    }

    ui.message?.let { msg ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } },
            text = { Text(msg) },
        )
    }

    if (showHelp) HelpDialog { showHelp = false }
}

@Composable
private fun Filters(ui: UiState, vm: MainViewModel, visible: List<AppItem>) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = ui.query,
            onValueChange = vm::setQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search name or package") },
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (ui.tab) {
                Tab.BLOAT -> Safety.entries.forEach { s ->
                    FilterChip(
                        selected = s in ui.safetyFilter,
                        onClick = { vm.toggleSafety(s) },
                        label = { Text(s.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
                Tab.ALL -> FilterChip(
                    selected = ui.showSystemOnly,
                    onClick = vm::toggleSystemOnly,
                    label = { Text("System apps only") },
                )
                Tab.POWER, Tab.LANGUAGE, Tab.PERMS -> FilterChip(
                    selected = ui.powerIncludeSystem,
                    onClick = vm::togglePowerSystem,
                    label = { Text("Include system apps") },
                )
                Tab.REMOVED, Tab.TOOLS -> {}
            }
        }
        if (ui.tab == Tab.BLOAT) {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Preset:", style = MaterialTheme.typography.labelMedium)
                Preset.entries.forEach { p ->
                    AssistChip(onClick = { vm.applyPreset(p) }, label = { Text(p.label) })
                }
            }
        }
        if (visible.isNotEmpty()) {
            TextButton(onClick = { vm.selectAll(visible) }, contentPadding = ButtonDefaults.TextButtonContentPadding) {
                Text("Select all ${if (ui.tab in setOf(Tab.POWER, Tab.LANGUAGE, Tab.PERMS)) visible.size else visible.count { !it.isProtected }} shown")
            }
        }
    }
}

@Composable
private fun AppRow(app: AppItem, selected: Boolean, onToggle: () -> Unit) {
    val enabled = !app.isProtected
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (enabled) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
        } else {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Lock, "Protected", tint = MaterialTheme.colorScheme.outline)
            }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.label,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                app.bloat?.let { Spacer(Modifier.width(6.dp)); Badge(it.safety.label, safetyColor(it.safety)) }
                when (app.status) {
                    AppStatus.DISABLED -> { Spacer(Modifier.width(6.dp)); Badge("Disabled", Color.Gray) }
                    AppStatus.REMOVED -> { Spacer(Modifier.width(6.dp)); Badge("Removed", Color.Gray) }
                    AppStatus.INSTALLED -> {}
                }
                if (app.suspended) { Spacer(Modifier.width(6.dp)); Badge("Frozen", Color(0xFF0277BD)) }
            }
            Text(
                app.pkg,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val desc = when {
                app.isProtected -> "Protected: removing this can soft-brick the device."
                else -> app.bloat?.description
            }
            desc?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun Badge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(4.dp)) {
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    tab: Tab,
    enabled: Boolean,
    onClear: () -> Unit,
    onAction: (Action) -> Unit,
    onConfigure: () -> Unit,
) {
    BottomAppBar {
        TextButton(onClick = onClear) { Text("$count selected ✕") }
        Spacer(Modifier.weight(1f))
        if (tab == Tab.PERMS) {
            Button(onClick = onConfigure, enabled = enabled) { Text("Permissions…") }
        } else if (tab == Tab.LANGUAGE) {
            Button(onClick = onConfigure, enabled = enabled) { Text("Set language…") }
        } else if (tab == Tab.POWER) {
            Button(onClick = onConfigure, enabled = enabled) { Text("Configure…") }
        } else if (tab == Tab.REMOVED) {
            Button(onClick = { onAction(Action.RESTORE) }, enabled = enabled) { Text("Restore") }
        } else {
            TextButton(onClick = { onAction(Action.FREEZE) }, enabled = enabled) { Text("Freeze") }
            OutlinedButton(onClick = { onAction(Action.DISABLE) }, enabled = enabled) { Text("Disable") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onAction(Action.REMOVE) }, enabled = enabled) { Text("Remove") }
        }
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun ConfirmDialog(action: Action, targets: List<AppItem>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val risky = targets.filter {
        val s = it.bloat?.safety
        s == Safety.EXPERT || s == Safety.UNSAFE || (it.bloat == null && it.isSystem && action != Action.RESTORE)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${action.verb} ${targets.size} app(s)?") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    when (action) {
                        Action.REMOVE -> "Apps are uninstalled for your user only. They stay in the system " +
                            "partition and can be restored from the Removed tab, or by a factory reset."
                        Action.DISABLE -> "Apps are disabled for your user. Some Xiaomi system apps refuse " +
                            "to be disabled; use Remove for those."
                        Action.RESTORE -> "Selected apps will be reinstalled / re-enabled / unfrozen."
                        Action.FREEZE -> "Apps are frozen (pm suspend): they stay installed with their data, " +
                            "show greyed out and can't run. Unfreeze any time from the Removed tab."
                        Action.UNFREEZE -> "Selected apps will be unfrozen."
                    },
                )
                if (risky.isNotEmpty()) {
                    Spacer(Modifier.size(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(6.dp))
                                Text("Risky selection", fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "These are Expert/Unsafe or unknown system packages and may break features:",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            risky.forEach {
                                Text("• ${it.label} (${it.pkg})", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                targets.filter { it !in risky }.forEach {
                    Text("• ${it.label}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (risky.isNotEmpty())
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                else ButtonDefaults.buttonColors(),
            ) { Text(action.verb) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ShizukuSetup(state: ShizukuState, ctx: Context, onHelp: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Shizuku", style = MaterialTheme.typography.titleLarge)
                Text(
                    when (state) {
                        ShizukuState.NOT_RUNNING -> "Shizuku is not running. Install Shizuku and start it " +
                            "via Wireless debugging (no PC needed) or ADB."
                        ShizukuState.OUTDATED -> "Your Shizuku version is too old. Please update Shizuku."
                        ShizukuState.NO_PERMISSION -> if (ShizukuShell.permanentlyDenied())
                            "Permission was denied. Open Shizuku → Authorized apps and allow Xiaomi Utility Tool."
                        else "Xiaomi Utility Tool needs Shizuku permission to manage system apps."
                        ShizukuState.CONNECTING -> "Connecting to Shizuku…"
                        ShizukuState.READY -> "Ready"
                        ShizukuState.FAILED -> "Could not connect to Shizuku.\n\n${ShizukuShell.lastError ?: ""}\n\n" +
                            "Try: stop and restart Shizuku, set Shizuku and Xiaomi Utility Tool battery saver to " +
                            "\"No restrictions\", then tap Retry."
                    },
                )
                when (state) {
                    ShizukuState.NO_PERMISSION -> Button(onClick = { ShizukuShell.requestPermission() }) {
                        Text("Grant permission")
                    }
                    ShizukuState.CONNECTING -> Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                        OutlinedButton(onClick = { ShizukuShell.retry() }) { Text("Retry") }
                    }
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openShizuku(ctx) }) { Text("Open Shizuku") }
                        OutlinedButton(onClick = { ShizukuShell.retry() }) { Text("Retry") }
                    }
                }
            }
        }
        TextButton(onClick = onHelp) {
            Icon(Icons.AutoMirrored.Filled.HelpOutline, null)
            Spacer(Modifier.width(6.dp))
            Text("How to set up on Xiaomi")
        }
    }
}

@Composable
private fun HelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Help & safety") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(HELP_TEXT, style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}

private val HELP_TEXT = """
SETUP ON XIAOMI (MIUI / HyperOS CN)
1. Settings → My device → All specs → tap "MIUI/OS version" 7 times to enable Developer options.
2. Settings → Additional settings → Developer options:
   • enable USB debugging
   • enable "USB debugging (Security settings)" (needs a SIM + Xiaomi account; required for some restores)
   • enable Wireless debugging (Android 11+)
3. Install Shizuku (GitHub: RikkaApps/Shizuku), open it and tap "Start via Wireless debugging", then pair using the notification.
4. Return here and grant permission.

Tip: In Security → Battery, set Shizuku to "No restrictions" or MIUI may kill it.

HOW IT WORKS
• Remove = pm uninstall -k --user 0 <pkg>. The APK stays in /system; nothing is deleted from the partition and data is kept.
• Disable = pm disable-user. Xiaomi blocks disabling some apps; use Remove instead.
• Restore = cmd package install-existing / pm enable.
• A factory reset restores everything.

WHITELIST TAB
Select apps → Configure… → choose options → Enable (or Revert):
• Battery optimization whitelist = cmd deviceidle whitelist +<pkg>
• Autostart = MIUI app-op 10008 set to allow
• No battery restrictions = RUN_IN_BACKGROUND / RUN_ANY_IN_BACKGROUND allowed, standby bucket "active", and MIUI battery saver set to "No restrictions" (PowerKeeper)
• Lock in Recents = MIUI ProcessManager locked-app list (same as the padlock in Recents)
If a change fails, turn on "USB debugging (Security settings)" or use the ⚙ button on the app to open Xiaomi's own settings page.

LANGUAGE TAB (Android 13+)
Select apps → Set language… → pick a language (or System default to reset). Uses cmd locale set-app-locales, so it works for any app, even if its own settings have no language option. An app can only show languages it includes translations for; the dialog marks which languages the selected apps include.

PERMISSIONS TAB
Select apps → Permissions… → Allow / Deny per group, or "Deny sensitive" for a quick privacy lockdown (location, camera, mic, contacts, phone, SMS, call log, calendar, files, sensors, clipboard, MIUI pop-ups and lock screen). Uses pm grant / pm revoke and app-ops.

INSTALL APK (menu)
Installs .apk, split bundles (.apks, .xapk, zip of APKs, incl. XAPK OBB data) through Shizuku, skipping MIUI's installer and security scan. You can also open APK files with Xiaomi Utility Tool from a file manager. If it fails with USER_RESTRICTED, turn on "Install via USB" in Developer options.

SAFETY
• Stick to "Recommended" unless you know what a package does.
• Protected (locked) packages can't be touched: removing them can cause boot loops.
• Before removing a keyboard, browser or launcher, install a replacement and set it as default.
• Do NOT remove com.xiaomi.xmsf on CN ROMs: most Chinese apps push notifications through it.
• "Back up app list" saves removed/disabled apps and Whitelist-tab settings to a JSON file. "Restore app list" re-applies it, e.g. after a factory reset, an OTA update that brought apps back, or on another phone. You see a preview first.
• Use "Copy ADB restore script" from the menu and keep it somewhere. If the phone misbehaves you can run it from a PC with adb.
• You use this tool at your own risk.
""".trimIndent()

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }
}

private fun copy(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("restore script", text))
    Toast.makeText(ctx, "Restore script copied", Toast.LENGTH_SHORT).show()
}

private fun openShizuku(ctx: Context) {
    val launch = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
    val intent = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Shizuku/releases"))
    ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
