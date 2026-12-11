package io.github.bortokox.xiaomiutilitytool.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bortokox.xiaomiutilitytool.data.Language
import io.github.bortokox.xiaomiutilitytool.data.RestorePlan

@Composable
fun RestoreDialog(plan: RestorePlan, onRestore: (Boolean, Boolean, Boolean, Boolean) -> Unit, onDismiss: () -> Unit) {
    var remove by remember { mutableStateOf(plan.toRemove.isNotEmpty()) }
    var disable by remember { mutableStateOf(plan.toDisable.isNotEmpty()) }
    var power by remember { mutableStateOf(plan.power.isNotEmpty()) }
    var langs by remember { mutableStateOf(plan.languages.isNotEmpty()) }
    val b = plan.backup

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore app list") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "Backup from ${b.device.ifBlank { "unknown device" }}\n${b.created.replace('T', ' ')}" +
                        (if (b.rom.isNotBlank()) "\n${b.rom}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (plan.skipped > 0) {
                    Text(
                        "${plan.skipped} package(s) in the backup aren't on this phone or are protected, so they're skipped.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.size(8.dp))
                Section(
                    "Remove ${plan.toRemove.size} app(s)", remove, plan.toRemove.isNotEmpty(),
                    plan.toRemove.map { it.label },
                ) { remove = it }
                Section(
                    "Disable ${plan.toDisable.size} app(s)", disable, plan.toDisable.isNotEmpty(),
                    plan.toDisable.map { it.label },
                ) { disable = it }
                Section(
                    "Whitelist settings for ${plan.power.size} app(s)", power, plan.power.isNotEmpty(),
                    plan.power.map { (a, o) -> "${a.label}: " + o.sortedBy { it.ordinal }.joinToString { it.label } },
                ) { power = it }
                Section(
                    "Language for ${plan.languages.size} app(s)", langs, plan.languages.isNotEmpty(),
                    plan.languages.map { (a, t) -> "${a.label}: ${Language.describe(t)}" },
                ) { langs = it }
                Text(
                    "Only changes that differ from this phone's current state are listed.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onRestore(remove, disable, power, langs) }, enabled = remove || disable || power || langs) {
                Text("Restore")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Section(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    items: List<String>,
    onChange: (Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked && enabled, onCheckedChange = null, enabled = enabled)
            Spacer(Modifier.width(8.dp))
            Text(title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (items.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide" else "Show") }
            }
        }
        if (expanded) {
            items.forEach {
                Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 32.dp))
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
    }
}
