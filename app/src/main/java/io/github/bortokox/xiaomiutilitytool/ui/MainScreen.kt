package io.github.bortokox.xiaomiutilitytool.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.History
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
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
    var showLanguage by rememberSaveable { mutableStateOf(false) }
    var infoApp by remember { mutableStateOf<AppItem?>(null) }
    var showLog by rememberSaveable { mutableStateOf(false) }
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
    val section = Section.of(ui.tab)
    val lastTab = remember { mutableStateMapOf<Section, Tab>() }
    LaunchedEffect(ui.tab) { lastTab[section] = ui.tab }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_name))
                        Text(
                            stringResource(if (shizuku == ShizukuState.READY) R.string.shizuku_connected else R.string.shizuku_not_connected),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (shizuku == ShizukuState.READY) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.reload() }, enabled = shizuku == ShizukuState.READY) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.cd_refresh))
                    }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.cd_more)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_wizard)) },
                            leadingIcon = { Icon(Icons.Default.AutoFixHigh, null) },
                            onClick = { menuOpen = false; vm.openWizard() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_activity)) },
                            leadingIcon = { Icon(Icons.Default.History, null) },
                            onClick = { menuOpen = false; showLog = true },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_install)) },
                            enabled = !ui.running,
                            onClick = { menuOpen = false; installLauncher.launch(arrayOf("*/*")) },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_backup)) },
                            enabled = shizuku == ShizukuState.READY && !ui.running && ui.apps.isNotEmpty(),
                            onClick = { menuOpen = false; backupLauncher.launch(vm.backupFileName()) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_restore)) },
                            enabled = shizuku == ShizukuState.READY && !ui.running && ui.apps.isNotEmpty(),
                            onClick = {
                                menuOpen = false
                                restoreLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_copy_script)) },
                            onClick = {
                                menuOpen = false
                                copy(ctx, vm.restoreScriptForRemoved())
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_language)) },
                            leadingIcon = { Icon(Icons.Default.Language, null) },
                            onClick = { menuOpen = false; showLanguage = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_help)) },
                            onClick = { menuOpen = false; showHelp = true },
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (ui.selected.isEmpty() || shizuku != ShizukuState.READY) {
                NavigationBar {
                    Section.entries.forEach { sec ->
                        NavigationBarItem(
                            selected = section == sec,
                            onClick = { vm.setTab(lastTab[sec] ?: sec.tabs.first()) },
                            icon = { Icon(sec.icon, null) },
                            label = { Text(stringResource(sec.labelRes), maxLines = 1) },
                        )
                    }
                }
            } else {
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
            if (shizuku != ShizukuState.READY && section.needsShizuku) {
                ShizukuSetup(shizuku, ctx) { showHelp = true }
            } else {
                Column(Modifier.fillMaxSize()) {
                    ui.updatePlan?.let { plan ->
                        if (shizuku == ShizukuState.READY) UpdateBanner(plan.size, !ui.running, vm::reviewUpdate, vm::ignoreUpdate)
                    }
                    if (section.tabs.size > 1) {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                            section.tabs.forEachIndexed { i, t ->
                                val count = when (t) {
                                    Tab.REMOVED -> ui.apps.count { it.status != AppStatus.INSTALLED || it.suspended }
                                    Tab.BLOAT -> ui.apps.count { it.bloat != null && it.status == AppStatus.INSTALLED }
                                    else -> null
                                }
                                SegmentedButton(
                                    selected = ui.tab == t,
                                    onClick = { vm.setTab(t) },
                                    shape = SegmentedButtonDefaults.itemShape(i, section.tabs.size),
                                    icon = {},
                                ) {
                                    Text(
                                        if (count != null && count > 0) stringResource(R.string.tab_count, t.title, count) else t.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        tabHint(ui.tab),
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (ui.tab !in setOf(Tab.TOOLS, Tab.TRANSLATE, Tab.GLOBAL, Tab.PRIVACY, Tab.CHANNELS)) Filters(ui, vm, visible)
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
                        ui.tab == Tab.TRANSLATE -> TranslateScreen(ui, vm, shizuku)
                        ui.tab == Tab.GLOBAL -> GlobalScreen(ui, vm)
                        ui.tab == Tab.PRIVACY -> PrivacyScreen(ui, vm)
                        ui.tab == Tab.CHANNELS -> ChannelsScreen(ui)
                        ui.loading && ui.apps.isEmpty() -> Centered { CircularProgressIndicator() }
                        ui.error != null -> Centered {
                            Text(stringResource(R.string.error_fmt, ui.error ?: ""), color = MaterialTheme.colorScheme.error)
                        }
                        visible.isEmpty() -> Centered {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    if (ui.tab == Tab.BLOAT) Icons.Default.CheckCircle else Icons.Default.SearchOff, null,
                                    Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline,
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    when (ui.tab) {
                                        Tab.BLOAT -> stringResource(R.string.empty_bloat)
                                        Tab.REMOVED -> stringResource(R.string.empty_removed)
                                        else -> stringResource(R.string.empty_match)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        ui.tab == Tab.LANGUAGE && !vm.langRepo.supported -> Centered {
                            Text(stringResource(R.string.lang_unsupported))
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
                                AppRow(app, app.pkg in ui.selected, onInfo = { infoApp = app }) { vm.toggle(app.pkg) }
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

    if (showLanguage) AppLanguageDialog { showLanguage = false }
    infoApp?.let { AppInfoDialog(it) { infoApp = null } }
    if (ui.lastResults == null && !ui.wizardOpen) ui.suggestions?.let { SuggestionsDialog(it, vm::dismissSuggestions) }
    if (showLog) ActivityLogDialog { showLog = false }
    if (ui.wizardOpen) SetupWizard(vm, ui, shizuku, vm::closeWizard)

    ui.lastResults?.let { results ->
        AlertDialog(
            onDismissRequest = vm::dismissResults,
            confirmButton = { TextButton(onClick = vm::dismissResults) { Text(stringResource(R.string.ok)) } },
            title = {
                val ok = results.count { it.ok }
                Text(stringResource(R.string.results_summary, ok, results.size))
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
            fromUpdate = ui.restoreFromUpdate,
            onRestore = { r, d, p, l, st -> vm.runRestore(plan, r, d, p, l, st) },
            onDismiss = vm::dismissRestore,
        )
    }

    ui.update?.let { u ->
        AlertDialog(
            onDismissRequest = vm::dismissUpdate,
            title = { Text(stringResource(R.string.update_title, u.version)) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.update_current, io.github.bortokox.xiaomiutilitytool.BuildConfig.VERSION_NAME))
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
                }) { Text(stringResource(if (u.apkUrl != null) R.string.update_download else R.string.update_open)) }
            },
            dismissButton = { TextButton(onClick = vm::dismissUpdate) { Text(stringResource(R.string.update_later)) } },
        )
    }

    ui.message?.let { msg ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text(stringResource(R.string.ok)) } },
            text = { Text(msg) },
        )
    }

    if (showHelp) HelpDialog { showHelp = false }
}

@Composable
private fun Filters(ui: UiState, vm: MainViewModel, visible: List<AppItem>) {
    var presetMenu by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value = ui.query,
            onValueChange = vm::setQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (ui.query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) }
            },
            placeholder = { Text(stringResource(R.string.search_hint)) },
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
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
                    label = { Text(stringResource(R.string.filter_system_only)) },
                )
                Tab.POWER, Tab.LANGUAGE, Tab.PERMS -> FilterChip(
                    selected = ui.powerIncludeSystem,
                    onClick = vm::togglePowerSystem,
                    label = { Text(stringResource(R.string.filter_include_system)) },
                )
                else -> {}
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (ui.tab == Tab.BLOAT) {
                Box {
                    TextButton(onClick = { presetMenu = true }) {
                        Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.quick_select))
                    }
                    DropdownMenu(expanded = presetMenu, onDismissRequest = { presetMenu = false }) {
                        Preset.entries.forEach { p ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(p.label)
                                        Text(p.help, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = { presetMenu = false; vm.applyPreset(p) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (visible.isNotEmpty()) {
                TextButton(onClick = { vm.selectAll(visible) }) {
                    Icon(Icons.Default.SelectAll, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.select_all_shown, if (ui.tab in setOf(Tab.POWER, Tab.LANGUAGE, Tab.PERMS)) visible.size else visible.count { !it.isProtected }))
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppItem, selected: Boolean, onInfo: () -> Unit, onToggle: () -> Unit) {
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
                Icon(Icons.Default.Lock, stringResource(R.string.protected_), tint = MaterialTheme.colorScheme.outline)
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
                    AppStatus.DISABLED -> { Spacer(Modifier.width(6.dp)); Badge(stringResource(R.string.badge_disabled), Color.Gray) }
                    AppStatus.REMOVED -> { Spacer(Modifier.width(6.dp)); Badge(stringResource(R.string.badge_removed), Color.Gray) }
                    AppStatus.INSTALLED -> {}
                }
                if (app.suspended) { Spacer(Modifier.width(6.dp)); Badge(stringResource(R.string.badge_frozen), Color(0xFF0277BD)) }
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
                app.isProtected -> stringResource(R.string.protected_desc)
                else -> app.bloat?.description
            }
            desc?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!app.isProtected) {
                Text(
                    stringResource(R.string.if_removed_fmt, removalImpact(app)),
                    style = MaterialTheme.typography.labelSmall,
                    color = impactColor(app),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onInfo) {
            Icon(Icons.Outlined.Info, stringResource(R.string.cd_app_info), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
        TextButton(onClick = onClear) { Text(stringResource(R.string.selected_count, count)) }
        Spacer(Modifier.weight(1f))
        if (tab == Tab.PERMS) {
            Button(onClick = onConfigure, enabled = enabled) { Text(stringResource(R.string.btn_permissions)) }
        } else if (tab == Tab.LANGUAGE) {
            Button(onClick = onConfigure, enabled = enabled) { Text(stringResource(R.string.btn_set_language)) }
        } else if (tab == Tab.POWER) {
            Button(onClick = onConfigure, enabled = enabled) { Text(stringResource(R.string.btn_configure)) }
        } else if (tab == Tab.REMOVED) {
            Button(onClick = { onAction(Action.RESTORE) }, enabled = enabled) { Text(Action.RESTORE.verb) }
        } else {
            TextButton(onClick = { onAction(Action.FREEZE) }, enabled = enabled) { Text(Action.FREEZE.verb) }
            OutlinedButton(onClick = { onAction(Action.DISABLE) }, enabled = enabled) { Text(Action.DISABLE.verb) }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onAction(Action.REMOVE) }, enabled = enabled) { Text(Action.REMOVE.verb) }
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
        title = { Text(stringResource(R.string.confirm_title, action.verb, targets.size)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    when (action) {
                        Action.REMOVE -> stringResource(R.string.confirm_remove)
                        Action.DISABLE -> stringResource(R.string.confirm_disable)
                        Action.RESTORE -> stringResource(R.string.confirm_restore)
                        Action.FREEZE -> stringResource(R.string.confirm_freeze)
                        Action.UNFREEZE -> stringResource(R.string.confirm_unfreeze)
                    },
                )
                if (risky.isNotEmpty()) {
                    Spacer(Modifier.size(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.risky_title), fontWeight = FontWeight.Bold)
                            }
                            Text(
                                stringResource(R.string.risky_body),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            risky.forEach {
                                Text("• ${it.label} (${it.pkg})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                if (action != Action.RESTORE && action != Action.UNFREEZE) {
                                    Text(removalImpact(it), style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
                val explain = action != Action.RESTORE && action != Action.UNFREEZE
                if (explain) Text(stringResource(R.string.confirm_effects), style = MaterialTheme.typography.labelLarge)
                targets.filter { it !in risky }.forEach {
                    Text("• ${it.label}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    if (explain) {
                        Text(removalImpact(it), style = MaterialTheme.typography.bodySmall, color = impactColor(it),
                            modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
                    }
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
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ShizukuSetup(state: ShizukuState, ctx: Context, onHelp: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppBanner()
        ShizukuStatusCard(state, ctx)
        TextButton(onClick = onHelp) {
            Icon(Icons.AutoMirrored.Filled.HelpOutline, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.shizuku_howto))
        }
    }
}

@Composable
internal fun ShizukuStatusCard(state: ShizukuState, ctx: Context) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Shizuku", style = MaterialTheme.typography.titleLarge)
            Text(
                when (state) {
                    ShizukuState.NOT_RUNNING -> stringResource(R.string.shizuku_not_running)
                    ShizukuState.OUTDATED -> stringResource(R.string.shizuku_outdated)
                    ShizukuState.NO_PERMISSION -> if (ShizukuShell.permanentlyDenied())
                        stringResource(R.string.shizuku_denied)
                    else stringResource(R.string.shizuku_need_perm)
                    ShizukuState.CONNECTING -> stringResource(R.string.shizuku_connecting)
                    ShizukuState.READY -> stringResource(R.string.shizuku_ready)
                    ShizukuState.FAILED -> stringResource(R.string.shizuku_failed, ShizukuShell.lastError ?: "")
                },
            )
            when (state) {
                ShizukuState.NO_PERMISSION -> Button(onClick = { ShizukuShell.requestPermission() }) {
                    Text(stringResource(R.string.shizuku_grant))
                }
                ShizukuState.CONNECTING -> Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator()
                    OutlinedButton(onClick = { ShizukuShell.retry() }) { Text(stringResource(R.string.retry)) }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { openShizuku(ctx) }) { Text(stringResource(R.string.shizuku_open)) }
                    OutlinedButton(onClick = { ShizukuShell.retry() }) { Text(stringResource(R.string.retry)) }
                }
            }
        }
    }
}

@Composable
private fun HelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.menu_help)) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.help_text), style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}



@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }
}

internal fun copy(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("restore script", text))
    Toast.makeText(ctx, ctx.getString(R.string.script_copied), Toast.LENGTH_SHORT).show()
}

private fun openShizuku(ctx: Context) {
    val launch = ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
    val intent = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Shizuku/releases"))
    ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}


/** Bottom navigation: similar actions grouped together. */
enum class Section(@StringRes val labelRes: Int, val icon: ImageVector, val tabs: List<Tab>, val needsShizuku: Boolean = true) {
    APPS(R.string.sec_apps, Icons.Default.Apps, listOf(Tab.BLOAT, Tab.ALL, Tab.REMOVED)),
    CONTROL(R.string.sec_control, Icons.Default.Tune, listOf(Tab.POWER, Tab.PERMS, Tab.CHANNELS, Tab.LANGUAGE)),
    TRANSLATE(R.string.sec_translate, Icons.Default.Translate, listOf(Tab.TRANSLATE), needsShizuku = false),
    SYSTEM(R.string.sec_system, Icons.Default.PhoneAndroid, listOf(Tab.GLOBAL, Tab.PRIVACY, Tab.TOOLS)),
    ;

    companion object {
        fun of(t: Tab) = entries.first { t in it.tabs }
    }
}

@Composable
private fun tabHint(t: Tab): String = stringResource(
    when (t) {
        Tab.BLOAT -> R.string.hint_bloat
        Tab.ALL -> R.string.hint_all
        Tab.REMOVED -> R.string.hint_removed
        Tab.POWER -> R.string.hint_power
        Tab.PERMS -> R.string.hint_perms
        Tab.LANGUAGE -> R.string.hint_language
        Tab.TRANSLATE -> R.string.hint_translate
        Tab.GLOBAL -> R.string.hint_global
        Tab.TOOLS -> R.string.hint_tools
        Tab.PRIVACY -> R.string.hint_privacy
        Tab.CHANNELS -> R.string.hint_channels
    }
)

/** Shown after a system update undid some of the user's changes. */
@Composable
private fun UpdateBanner(changes: Int, enabled: Boolean, onReview: () -> Unit, onIgnore: () -> Unit) {
    androidx.compose.material3.Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, null)
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.upd_banner_title), style = MaterialTheme.typography.titleSmall)
            }
            Text(
                stringResource(R.string.upd_banner_text, changes),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                androidx.compose.material3.TextButton(onClick = onIgnore, enabled = enabled) { Text(stringResource(R.string.upd_ignore)) }
                androidx.compose.material3.Button(onClick = onReview, enabled = enabled) { Text(stringResource(R.string.upd_review)) }
            }
        }
    }
}
