package io.github.bortokox.xiaomiutilitytool.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.AppChoice
import io.github.bortokox.xiaomiutilitytool.data.CheckId
import io.github.bortokox.xiaomiutilitytool.data.CheckState
import io.github.bortokox.xiaomiutilitytool.data.FixKind
import androidx.compose.foundation.layout.width
import io.github.bortokox.xiaomiutilitytool.data.FirstDay
import io.github.bortokox.xiaomiutilitytool.data.GlobalRepository
import io.github.bortokox.xiaomiutilitytool.data.HourFormat
import io.github.bortokox.xiaomiutilitytool.data.Language
import io.github.bortokox.xiaomiutilitytool.data.TempUnit
import io.github.bortokox.xiaomiutilitytool.util.str
import java.util.Locale

@Composable
fun GlobalScreen(ui: UiState, main: MainViewModel) {
    val vm: GlobalViewModel = viewModel()
    val s by vm.state.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        if (s.busy) {
            val p = s.progress
            if (p != null && p.second > 0) LinearProgressIndicator(progress = { p.first.toFloat() / p.second }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        GoogleChecklistCard(ui, s, vm, main)
        LanguageCard(s, vm)
        Section(str(R.string.rg_title), str(R.string.rg_desc)) { RegionContent(s, vm) }
        NotificationsCard(ui, s, vm)
        NetworkCard(s, vm)
        Spacer(Modifier.size(24.dp))
    }

    s.results?.let { ResultsListDialog(it, vm::dismissResults) }
}

private fun displayName(tag: String): String {
    val l = Locale.forLanguageTag(tag)
    return l.getDisplayName(l).replaceFirstChar { it.titlecase(l) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageCard(s: GlobalState, vm: GlobalViewModel) {
    val current = remember(s.systemLocales) { Locale.forLanguageTag(s.systemLocales.substringBefore(',')) }
    val currentBase = remember(current) { current.stripExtensions().toLanguageTag() }
    var base by remember(currentBase) { mutableStateOf(Language.ALL.firstOrNull { it.tag.equals(currentBase, true) }?.tag ?: "pl-PL") }
    var firstDay by remember(current) { mutableStateOf(FirstDay.entries.firstOrNull { it.ext != null && it.ext == current.getUnicodeLocaleType("fw") } ?: FirstDay.AUTO) }
    var temp by remember(current) { mutableStateOf(TempUnit.entries.firstOrNull { it.ext != null && it.ext == current.getUnicodeLocaleType("mu") } ?: TempUnit.AUTO) }
    var hour by remember(s.hour) { mutableStateOf(s.hour) }

    Section(str(R.string.gl_lang_title), str(R.string.gl_lang_desc)) {
        Text(str(R.string.current_fmt, "${displayName(currentBase)} (${s.systemLocales})"), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.size(6.dp))
        Picker(
            str(R.string.gl_language),
            Language.ALL.firstOrNull { it.tag == base }?.let { "${it.nativeName} · ${it.tag}" } ?: base,
            Language.ALL.map { AppChoice(it.tag, "${it.nativeName} — ${it.localName}") },
        ) { base = it.pkg }

        if (vm.repo.regionalFormatsSupported) {
            Text(str(R.string.gl_first_day), fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(FirstDay.AUTO to R.string.gl_auto, FirstDay.MON to R.string.gl_monday, FirstDay.SUN to R.string.gl_sunday, FirstDay.SAT to R.string.gl_saturday)
                    .forEach { (v, l) -> FilterChip(selected = firstDay == v, onClick = { firstDay = v }, label = { Text(str(l)) }) }
            }
            Text(str(R.string.gl_temperature), fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(TempUnit.AUTO to R.string.gl_auto, TempUnit.CELSIUS to R.string.gl_celsius, TempUnit.FAHRENHEIT to R.string.gl_fahrenheit)
                    .forEach { (v, l) -> FilterChip(selected = temp == v, onClick = { temp = v }, label = { Text(str(l)) }) }
            }
        }
        Text(str(R.string.gl_time_format), fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(HourFormat.AUTO to R.string.gl_auto, HourFormat.H24 to R.string.gl_24h, HourFormat.H12 to R.string.gl_12h)
                .forEach { (v, l) -> FilterChip(selected = hour == v, onClick = { hour = v }, label = { Text(str(l)) }) }
        }
        Spacer(Modifier.size(6.dp))
        Button(onClick = { vm.setLanguage(base, firstDay, temp, hour) }, enabled = !s.busy) { Text(str(R.string.apply)) }
        Text(str(R.string.gl_lang_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Phone country (from the system locale) and the ROM region; used by the Global tab and the wizard. */
@Composable
internal fun RegionContent(s: GlobalState, vm: GlobalViewModel) {
    val ctx = LocalContext.current
    val current = remember(s.systemLocales) { vm.repo.systemRegion() }
    val countries = remember {
        GlobalRepository.COUNTRIES.map { cc -> AppChoice(cc, "${GlobalRepository.flag(cc)} ${countryName(cc)}") }
            .sortedBy { it.label.substringAfter(' ').lowercase() }
    }
    var picked by remember(current) { mutableStateOf(current.takeIf { it.isNotEmpty() && it != "CN" } ?: "PL") }

    Text(
        str(R.string.rg_current, if (current.isEmpty()) "—" else "${GlobalRepository.flag(current)} ${countryName(current)}"),
        style = MaterialTheme.typography.bodySmall,
    )
    s.romRegion?.let {
        Text(str(R.string.rg_rom, it), style = MaterialTheme.typography.bodySmall,
            color = if (it == "CN") Color(0xFFEF6C00) else MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Picker(str(R.string.rg_country), countries.firstOrNull { it.pkg == picked }?.label ?: picked, countries) { picked = it.pkg }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { vm.setRegion(picked) }, enabled = !s.busy && picked != current) { Text(str(R.string.apply)) }
        OutlinedButton(onClick = {
            vm.openRegionSettings { Toast.makeText(ctx, str(R.string.rg_open_failed), Toast.LENGTH_LONG).show() }
        }) { Text(str(R.string.rg_open)) }
    }
    Text(str(R.string.rg_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun countryName(cc: String): String =
    Locale.Builder().setRegion(cc).build().displayCountry.ifBlank { cc }

@Composable
private fun NotificationsCard(ui: UiState, s: GlobalState, vm: GlobalViewModel) {
    val apps = remember(ui.apps) { vm.repo.notificationApps(ui.apps) }
    LaunchedEffect(apps) { vm.loadNotifications(apps) }

    Section(str(R.string.gl_notif_title), str(R.string.gl_notif_desc)) {
        if (apps.isEmpty()) {
            Text(str(R.string.gl_notif_none), style = MaterialTheme.typography.bodySmall)
            return@Section
        }
        if (s.notifLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        apps.forEach { a ->
            val ok = s.notifStatus[a.pkg]
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.label)
                    Text(a.pkg, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                }
                when (ok) {
                    true -> Badge(str(R.string.gl_notif_ok), Color(0xFF2E7D32))
                    false -> Badge(str(R.string.gl_notif_needs_fix), Color(0xFFEF6C00))
                    null -> Badge("…", Color.Gray)
                }
            }
        }
        Spacer(Modifier.size(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.fixNotifications(apps, true) }, enabled = !s.busy) { Text(str(R.string.gl_notif_fix, apps.size)) }
            OutlinedButton(onClick = { vm.fixNotifications(apps, false) }, enabled = !s.busy) { Text(str(R.string.revert)) }
        }
        Text(str(R.string.gl_notif_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NetworkCard(s: GlobalState, vm: GlobalViewModel) {
    Section(str(R.string.gl_net_title), str(R.string.gl_net_desc)) {
        val n = s.network
        Text(str(R.string.gl_net_check, n?.captivePortal ?: str(R.string.gl_rom_default)), style = MaterialTheme.typography.bodySmall)
        Text(str(R.string.gl_net_time, n?.ntp ?: str(R.string.gl_rom_default)), style = MaterialTheme.typography.bodySmall)
        if (n?.global == true) Text(str(R.string.gl_net_is_global), color = Color(0xFF2E7D32), style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.setNetwork(true) }, enabled = !s.busy) { Text(str(R.string.gl_net_apply)) }
            OutlinedButton(onClick = { vm.setNetwork(false) }, enabled = !s.busy) { Text(str(R.string.gl_net_restore)) }
        }
        Text(str(R.string.gl_net_note, GlobalRepository.NTP), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GoogleChecklistCard(ui: UiState, s: GlobalState, vm: GlobalViewModel, main: MainViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(ui.apps) { vm.runChecks(ui.apps) }
    // Account and location are changed in Settings: check again when the user comes back.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val apps by androidx.compose.runtime.rememberUpdatedState(ui.apps)
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.runChecks(apps)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Section(str(R.string.gc_title), str(R.string.gc_desc)) {
        val checks = s.checks
        if (checks == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Section
        }
        val ok = checks.count { it.state == CheckState.OK }
        Text(
            str(R.string.gc_summary, ok, checks.size),
            fontWeight = FontWeight.Medium,
            color = if (ok == checks.size) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface,
        )
        if (s.checksLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 2.dp))
        checks.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (c.state) { CheckState.OK -> "✓"; CheckState.WARN -> "!"; CheckState.FAIL -> "✗" },
                    color = when (c.state) {
                        CheckState.OK -> Color(0xFF2E7D32); CheckState.WARN -> Color(0xFFEF6C00); CheckState.FAIL -> MaterialTheme.colorScheme.error
                    },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(22.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(str(c.id.titleRes), style = MaterialTheme.typography.bodyMedium)
                    Text(c.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (c.state != CheckState.OK && c.fixable) {
                    when (c.id.fix) {
                        FixKind.AUTO -> TextButton(onClick = { vm.fixChecks(ui.apps, listOf(c.id)) { main.reload() } }, enabled = !s.busy) {
                            Text(str(R.string.gc_fix))
                        }
                        FixKind.OPEN_SETTINGS -> TextButton(onClick = {
                            val i = if (c.id == CheckId.ACCOUNT) {
                                android.content.Intent(android.provider.Settings.ACTION_ADD_ACCOUNT)
                                    .putExtra(android.provider.Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google"))
                            } else android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                            runCatching { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text(str(R.string.gc_open)) }
                        FixKind.NONE -> {}
                    }
                }
            }
        }
        val autoFixes = checks.count { it.state != CheckState.OK && it.fixable && it.id.fix == FixKind.AUTO }
        Spacer(Modifier.size(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.fixChecks(ui.apps, null) { main.reload() } }, enabled = !s.busy && autoFixes > 0) {
                Text(str(R.string.gc_fix_all, autoFixes))
            }
            OutlinedButton(onClick = { vm.runChecks(ui.apps) }, enabled = !s.checksLoading) { Text(str(R.string.gc_recheck)) }
        }
        Text(str(R.string.gc_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
