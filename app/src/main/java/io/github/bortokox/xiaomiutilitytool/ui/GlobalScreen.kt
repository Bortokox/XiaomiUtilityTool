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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.AppChoice
import io.github.bortokox.xiaomiutilitytool.data.FirstDay
import io.github.bortokox.xiaomiutilitytool.data.GlobalRepository
import io.github.bortokox.xiaomiutilitytool.data.HourFormat
import io.github.bortokox.xiaomiutilitytool.data.Language
import io.github.bortokox.xiaomiutilitytool.data.TempUnit
import io.github.bortokox.xiaomiutilitytool.util.str
import java.util.Locale

@Composable
fun GlobalScreen(ui: UiState) {
    val vm: GlobalViewModel = viewModel()
    val s by vm.state.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        if (s.busy) {
            val p = s.progress
            if (p != null && p.second > 0) LinearProgressIndicator(progress = { p.first.toFloat() / p.second }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        LanguageCard(s, vm)
        NotificationsCard(ui, s, vm)
        NetworkCard(s, vm)
        Spacer(Modifier.size(24.dp))
    }

    s.results?.let { results ->
        AlertDialog(
            onDismissRequest = vm::dismissResults,
            confirmButton = { TextButton(onClick = vm::dismissResults) { Text(str(R.string.ok)) } },
            title = { Text(str(R.string.results_summary, results.count { it.ok }, results.size)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    results.forEach { r ->
                        Text(
                            (if (r.ok) "✓ " else "✗ ") + r.action,
                            fontWeight = FontWeight.Medium,
                            color = if (r.ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        )
                        if (!r.ok || results.size == 1) Text(r.message, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.size(4.dp))
                    }
                }
            },
        )
    }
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
