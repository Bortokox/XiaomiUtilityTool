package io.github.bortokox.xiaomiutilitytool.ui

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
private fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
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
    Section("Xiaomi Utility Tool ${BuildConfig.VERSION_NAME}", ui.bloatListStatus ?: "Built-in bloatware list") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.checkUpdate() }) { Text("Check for updates") }
            OutlinedButton(onClick = { vm.refreshBloatList() }) { Text("Update app list") }
        }
    }
}

// ---------------------------------------------------------------- Default apps

@Composable
private fun DefaultAppsCard(ui: UiState, vm: MainViewModel) {
    Section(
        "Default apps",
        "CN ROMs often reset these after updates. Set a replacement here before removing a stock app.",
    ) {
        ui.tools.roles.forEach { r ->
            val holderLabel = r.candidates.firstOrNull { it.pkg == r.holder }?.label ?: r.holder ?: "None"
            Picker(r.label, holderLabel, r.candidates) { vm.setRole(r.role, it.pkg) }
        }
        ui.tools.keyboards?.let { k ->
            val choices = k.all.map { (id, label) -> AppChoice(id, label) }
            val current = k.all.firstOrNull { it.first == k.current }?.second ?: k.current ?: "None"
            Picker("Keyboard", current, choices) { vm.setKeyboard(it.pkg) }
        }
        if (ui.tools.roles.any { it.role.endsWith("HOME") }) {
            Text(
                "Note: MIUI/HyperOS may not allow gesture navigation with third-party launchers.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Picker(title: String, current: String, choices: List<AppChoice>, onPick: (AppChoice) -> Unit) {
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
        "Private DNS",
        "System-wide encrypted DNS. AdGuard blocks most ads and trackers in apps and Xiaomi's system apps.",
    ) {
        val current = when (tw?.privateDnsMode) {
            "hostname" -> tw.privateDnsHost
            "opportunistic" -> "Automatic"
            "off" -> "Off"
            else -> "…"
        }
        Text("Current: $current", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.size(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = tw?.privateDnsMode == "off", onClick = { vm.setPrivateDns(null) }, label = { Text("Off") })
            FilterChip(selected = tw?.privateDnsMode == "opportunistic", onClick = { vm.setPrivateDns("") }, label = { Text("Automatic") })
            ToolsRepository.DNS_PRESETS.forEach { (h, name) ->
                FilterChip(
                    selected = tw?.privateDnsMode == "hostname" && tw.privateDnsHost == h,
                    onClick = { vm.setPrivateDns(h) },
                    label = { Text(name.substringBefore(" (")) },
                )
            }
            FilterChip(selected = custom, onClick = { custom = !custom }, label = { Text("Custom…") })
        }
        if (custom) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = host, onValueChange = { host = it.trim() }, singleLine = true,
                    placeholder = { Text("dns.example.com") }, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.setPrivateDns(host) }, enabled = host.isNotBlank()) { Text("Set") }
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
    Section("Display & animations") {
        Text("Animation speed", fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0f to "Off", 0.5f to "0.5x (faster)", 1f to "1x (default)", 1.5f to "1.5x").forEach { (v, l) ->
                FilterChip(selected = tw?.animationScale == v, onClick = { vm.setAnimationScale(v) }, label = { Text(l) })
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text("Refresh rate", fontWeight = FontWeight.Medium)
        val forced = tw?.minRefresh?.toInt()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = forced == null || forced == 0, onClick = { vm.setRefreshRate(null) }, label = { Text("Default") })
            tw?.supportedRefresh?.filter { it >= 60 }?.forEach { hz ->
                FilterChip(selected = forced == hz, onClick = { vm.setRefreshRate(hz) }, label = { Text("Always $hz Hz") })
            }
        }
        Text(
            "Some Xiaomi builds override this with their own refresh rate setting.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text("Screen density (DPI)", fontWeight = FontWeight.Medium)
        Text(
            "Current: ${tw?.densityOverride ?: tw?.densityPhysical ?: "…"}" +
                (tw?.densityPhysical?.let { " · default $it" } ?: "") + ". Lower = more content on screen.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = dpiText,
                onValueChange = { v -> dpiText = v.filter { it.isDigit() }.take(3) },
                singleLine = true,
                placeholder = { Text("e.g. 400") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { confirmDpi = dpiText.toIntOrNull() }, enabled = dpiText.toIntOrNull() in 200..800) {
                Text("Apply")
            }
            TextButton(onClick = { vm.setDensity(null) }) { Text("Reset") }
        }
    }
    confirmDpi?.let { dpi ->
        AlertDialog(
            onDismissRequest = { confirmDpi = null },
            title = { Text("Change density to $dpi?") },
            text = {
                Text(
                    "Very low or high values can make the screen hard to use. If that happens, connect a PC " +
                        "and run: adb shell wm density reset"
                )
            },
            confirmButton = { Button(onClick = { confirmDpi = null; vm.setDensity(dpi) }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { confirmDpi = null }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- Google

@Composable
private fun GoogleCard(ui: UiState, vm: MainViewModel) {
    val apps = ui.apps.associateBy { it.pkg }
    Section(
        "Google services",
        "Many CN ROMs ship Google Play services and the Play Store but keep them disabled.",
    ) {
        ToolsRepository.GOOGLE_PACKAGES.forEach { (pkg, name) ->
            val a = apps[pkg]
            val (state, color) = when {
                a == null -> "Not in ROM" to Color.Gray
                a.status == AppStatus.REMOVED -> "Removed" to Color(0xFFC62828)
                a.status == AppStatus.DISABLED -> "Disabled" to Color(0xFFEF6C00)
                a.suspended -> "Frozen" to Color(0xFFEF6C00)
                else -> "Enabled" to Color(0xFF2E7D32)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Badge(state, color)
            }
        }
        Spacer(Modifier.size(6.dp))
        Button(onClick = { vm.enableGoogle() }) { Text("Enable Google services") }
    }
}

// ---------------------------------------------------------------- Hidden settings

@Composable
private fun HiddenSettingsCard(vm: MainViewModel) {
    Section("Hidden settings", "Screens that are hard to find or hidden on Xiaomi phones.") {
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
