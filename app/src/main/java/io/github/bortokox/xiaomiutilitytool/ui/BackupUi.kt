package io.github.bortokox.xiaomiutilitytool.ui

import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.Action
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
fun RestoreDialog(
    plan: RestorePlan,
    fromUpdate: Boolean,
    onRestore: (Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var remove by remember { mutableStateOf(plan.toRemove.isNotEmpty()) }
    var disable by remember { mutableStateOf(plan.toDisable.isNotEmpty()) }
    var power by remember { mutableStateOf(plan.power.isNotEmpty()) }
    var langs by remember { mutableStateOf(plan.languages.isNotEmpty()) }
    var settings by remember { mutableStateOf(plan.settings.isNotEmpty()) }
    val b = plan.backup

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(if (fromUpdate) R.string.upd_dialog_title else R.string.restore_title)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                if (fromUpdate) {
                    Text(str(R.string.upd_dialog_intro), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(4.dp))
                }
                Text(
                    str(R.string.backup_from, b.device.ifBlank { str(R.string.unknown_device) }, b.created.replace('T', ' ')) +
                        (if (b.rom.isNotBlank()) "\n${b.rom}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (plan.skipped > 0) {
                    Text(
                        str(R.string.backup_skipped, plan.skipped),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.size(8.dp))
                Section(
                    str(R.string.backup_remove, plan.toRemove.size), remove, plan.toRemove.isNotEmpty(),
                    plan.toRemove.map { it.label },
                ) { remove = it }
                Section(
                    str(R.string.backup_disable, plan.toDisable.size), disable, plan.toDisable.isNotEmpty(),
                    plan.toDisable.map { it.label },
                ) { disable = it }
                Section(
                    str(R.string.backup_power, plan.power.size), power, plan.power.isNotEmpty(),
                    plan.power.map { (a, o) -> "${a.label}: " + o.sortedBy { it.ordinal }.joinToString { it.label } },
                ) { power = it }
                Section(
                    str(R.string.backup_langs, plan.languages.size), langs, plan.languages.isNotEmpty(),
                    plan.languages.map { (a, t) -> "${a.label}: ${Language.describe(t)}" },
                ) { langs = it }
                Section(
                    str(R.string.backup_settings, plan.settings.size), settings, plan.settings.isNotEmpty(),
                    plan.settings.map { (k, v) -> "$k = $v" },
                ) { settings = it }
                Text(
                    str(R.string.backup_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onRestore(remove, disable, power, langs, settings) },
                enabled = remove || disable || power || langs || settings,
            ) {
                Text(if (fromUpdate) str(R.string.upd_reapply) else Action.RESTORE.verb)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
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
                TextButton(onClick = { expanded = !expanded }) { Text(str(if (expanded) R.string.hide else R.string.show)) }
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
