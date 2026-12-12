package io.github.bortokox.xiaomiutilitytool.ui

import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import io.github.bortokox.xiaomiutilitytool.BuildConfig
import io.github.bortokox.xiaomiutilitytool.data.AppChoice
import io.github.bortokox.xiaomiutilitytool.data.AppStatus
import io.github.bortokox.xiaomiutilitytool.data.ToolsRepository

@Composable
fun ToolsScreen(ui: UiState, vm: MainViewModel) {
    val t = ui.tools
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        if (t.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        AboutCard(ui, vm)
        DefaultAppsCard(ui, vm)
        PrivateDnsCard(ui, vm)
        DisplayCard(ui, vm)
        GoogleCard(ui, vm)
        HiddenSettingsCard(vm)
        Spacer(Modifier.size(24.dp))
    }
}

@Composable
internal fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.size(8.dp))
            content()
        }
    }
}

// ---------------------------------------------------------------- About / updates

@Composable
private fun AboutCard(ui: UiState, vm: MainViewModel) {
    Section(str(R.string.tools_version, BuildConfig.VERSION_NAME), ui.bloatListStatus ?: str(R.string.tools_builtin_list)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.checkUpdate() }) { Text(str(R.string.tools_check_updates)) }
            OutlinedButton(onClick = { vm.refreshBloatList() }) { Text(str(R.string.tools_update_list)) }
        }
    }
}

// ---------------------------------------------------------------- Default apps

@Composable
private fun DefaultAppsCard(ui: UiState, vm: MainViewModel) {
    Section(
        str(R.string.tools_default_apps),
        str(R.string.tools_default_apps_desc),
    ) {
        ui.tools.roles.forEach { r ->
            val holderLabel = r.candidates.firstOrNull { it.pkg == r.holder }?.label ?: r.holder ?: str(R.string.none)
            Picker(r.label, holderLabel, r.candidates) { vm.setRole(r.role, it.pkg) }
        }
        ui.tools.keyboards?.let { k ->
            val choices = k.all.map { (id, label) -> AppChoice(id, label) }
            val current = k.all.firstOrNull { it.first == k.current }?.second ?: k.current ?: str(R.string.none)
            Picker(str(R.string.tools_keyboard), current, choices) { vm.setKeyboard(it.pkg) }
        }
        if (ui.tools.roles.any { it.role.endsWith("HOME") }) {
            Text(
                str(R.string.tools_launcher_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun Picker(title: String, current: String, choices: List<AppChoice>, onPick: (AppChoice) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(0.35f), fontWeight = FontWeight.Medium)
        Box(Modifier.weight(0.65f)) {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), enabled = choices.isNotEmpty()) {
                Text(current, Modifier.weight(1f), maxLines = 1)
                Icon(Icons.Default.ArrowDropDown, null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                choices.forEach { c ->
                    DropdownMenuItem(text = { Text(c.label) }, onClick = { open = false; onPick(c) })
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Private DNS

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivateDnsCard(ui: UiState, vm: MainViewModel) {
    val tw = ui.tools.tweaks
    var custom by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf("") }
    Section(
        str(R.string.tools_dns),
        str(R.string.tools_dns_desc),
    ) {
        val current = when (tw?.privateDnsMode) {
            "hostname" -> tw.privateDnsHost
            "opportunistic" -> str(R.string.dns_automatic)
            "off" -> str(R.string.off)
            else -> "…"
        }
        Text(str(R.string.current_fmt, current), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.size(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = tw?.privateDnsMode == "off", onClick = { vm.setPrivateDns(null) }, label = { Text(str(R.string.off)) })
            FilterChip(selected = tw?.privateDnsMode == "opportunistic", onClick = { vm.setPrivateDns("") }, label = { Text(str(R.string.dns_automatic)) })
            ToolsRepository.DNS_PRESETS.forEach { (h, name) ->
                FilterChip(
                    selected = tw?.privateDnsMode == "hostname" && tw.privateDnsHost == h,
                    onClick = { vm.setPrivateDns(h) },
                    label = { Text(name.substringBefore(" (")) },
                )
            }
            FilterChip(selected = custom, onClick = { custom = !custom }, label = { Text(str(R.string.custom)) })
        }
        if (custom) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = host, onValueChange = { host = it.trim() }, singleLine = true,
                    placeholder = { Text("dns.example.com") }, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.setPrivateDns(host) }, enabled = host.isNotBlank()) { Text(str(R.string.set)) }
            }
        }
    }
}

// ---------------------------------------------------------------- Display

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayCard(ui: UiState, vm: MainViewModel) {
    val tw = ui.tools.tweaks
    var dpiText by remember { mutableStateOf("") }
    var confirmDpi by remember { mutableStateOf<Int?>(null) }
    Section(str(R.string.tools_display)) {
        Text(str(R.string.tools_anim_speed), fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0f to str(R.string.off), 0.5f to str(R.string.anim_fast), 1f to str(R.string.anim_default), 1.5f to "1.5x").forEach { (v, l) ->
                FilterChip(selected = tw?.animationScale == v, onClick = { vm.setAnimationScale(v) }, label = { Text(l) })
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text(str(R.string.tools_refresh), fontWeight = FontWeight.Medium)
        val forced = tw?.minRefresh?.toInt()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = forced == null || forced == 0, onClick = { vm.setRefreshRate(null) }, label = { Text(str(R.string.default_)) })
            tw?.supportedRefresh?.filter { it >= 60 }?.forEach { hz ->
                FilterChip(selected = forced == hz, onClick = { vm.setRefreshRate(hz) }, label = { Text(str(R.string.refresh_always, hz)) })
            }
        }
        Text(
            str(R.string.tools_refresh_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text(str(R.string.tools_density), fontWeight = FontWeight.Medium)
        Text(
            str(R.string.density_current, (tw?.densityOverride ?: tw?.densityPhysical)?.toString() ?: "…") +
                (tw?.densityPhysical?.let { str(R.string.density_default, it) } ?: "") + str(R.string.density_hint),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = dpiText,
                onValueChange = { v -> dpiText = v.filter { it.isDigit() }.take(3) },
                singleLine = true,
                placeholder = { Text(str(R.string.density_example)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { confirmDpi = dpiText.toIntOrNull() }, enabled = dpiText.toIntOrNull() in 200..800) {
                Text(str(R.string.apply))
            }
            TextButton(onClick = { vm.setDensity(null) }) { Text(str(R.string.reset)) }
        }
    }
    confirmDpi?.let { dpi ->
        AlertDialog(
            onDismissRequest = { confirmDpi = null },
            title = { Text(str(R.string.density_confirm, dpi)) },
            text = {
                Text(
                    str(R.string.density_warning)
                )
            },
            confirmButton = { Button(onClick = { confirmDpi = null; vm.setDensity(dpi) }) { Text(str(R.string.apply)) } },
            dismissButton = { TextButton(onClick = { confirmDpi = null }) { Text(str(R.string.cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- Google

@Composable
private fun GoogleCard(ui: UiState, vm: MainViewModel) {
    val apps = ui.apps.associateBy { it.pkg }
    Section(
        str(R.string.tools_google),
        str(R.string.tools_google_desc),
    ) {
        ToolsRepository.GOOGLE_PACKAGES.forEach { (pkg, name) ->
            val a = apps[pkg]
            val (state, color) = when {
                a == null -> str(R.string.google_not_in_rom) to Color.Gray
                a.status == AppStatus.REMOVED -> str(R.string.badge_removed) to Color(0xFFC62828)
                a.status == AppStatus.DISABLED -> str(R.string.badge_disabled) to Color(0xFFEF6C00)
                a.suspended -> str(R.string.badge_frozen) to Color(0xFFEF6C00)
                else -> str(R.string.google_enabled) to Color(0xFF2E7D32)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Badge(state, color)
            }
        }
        Spacer(Modifier.size(6.dp))
        Button(onClick = { vm.enableGoogle() }) { Text(str(R.string.google_enable)) }
    }
}

// ---------------------------------------------------------------- Hidden settings

@Composable
private fun HiddenSettingsCard(vm: MainViewModel) {
    Section(str(R.string.tools_hidden), str(R.string.tools_hidden_desc)) {
        ToolsRepository.HIDDEN.forEach { h ->
            Row(
                Modifier.fillMaxWidth().clickable { vm.openHidden(h) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(h.title, style = MaterialTheme.typography.bodyMedium)
                    Text(h.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
