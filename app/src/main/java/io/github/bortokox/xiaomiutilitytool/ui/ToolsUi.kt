package io.github.bortokox.xiaomiutilitytool.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.InstallPlan
import io.github.bortokox.xiaomiutilitytool.data.PermChange
import io.github.bortokox.xiaomiutilitytool.data.PermGroup
import io.github.bortokox.xiaomiutilitytool.data.PermState

private val Granted = Color(0xFF2E7D32)
private val Denied = Color(0xFF9E9E9E)

// ---------------------------------------------------------------- Permissions

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermRow(app: AppItem, perms: Map<PermGroup, PermState>?, selected: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(app.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                app.pkg,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                Modifier.padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                when {
                    perms == null -> Badge("…", Denied)
                    perms.isEmpty() -> Badge("No permissions", Denied)
                    // Granted first, so the risky ones stand out.
                    else -> perms.entries.sortedBy { it.value != PermState.GRANTED }.forEach { (g, st) ->
                        when (st) {
                            PermState.GRANTED -> Badge("✓ ${g.label}", Granted)
                            PermState.DENIED -> Badge("✗ ${g.label}", Denied)
                            PermState.DEFAULT -> Badge("· ${g.label}", Denied)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermDialog(count: Int, onApply: (Map<PermGroup, PermChange>) -> Unit, onDismiss: () -> Unit) {
    var changes by remember { mutableStateOf(PermGroup.entries.associateWith { PermChange.KEEP }) }
    fun set(g: PermGroup, c: PermChange) { changes = changes + (g to c) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permissions for $count app(s)") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        changes = PermGroup.entries.associateWith { if (it.sensitive) PermChange.DENY else PermChange.KEEP }
                    }) { Text("Deny sensitive") }
                    TextButton(onClick = { changes = PermGroup.entries.associateWith { PermChange.KEEP } }) {
                        Text("Clear")
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    PermGroup.entries.forEach { g ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(g.label, style = MaterialTheme.typography.bodyMedium)
                                if (g.miui) {
                                    Text("MIUI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            listOf(PermChange.ALLOW to "Allow", PermChange.DENY to "Deny").forEach { (c, t) ->
                                Spacer(Modifier.width(4.dp))
                                FilterChip(
                                    selected = changes[g] == c,
                                    onClick = { set(g, if (changes[g] == c) PermChange.KEEP else c) },
                                    label = { Text(t, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    "Unselected rows stay as they are. Apps restart when a permission is revoked. Groups an app " +
                        "doesn't request are skipped.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(changes) },
                enabled = changes.values.any { it != PermChange.KEEP },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- APK installer

@Composable
fun InstallDialog(
    plan: InstallPlan,
    canInstall: Boolean,
    onInstall: (allowDowngrade: Boolean, grantAll: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val downgrade = plan.kind == "Downgrade"
    var allowDowngrade by remember { mutableStateOf(downgrade) }
    var grantAll by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${plan.kind}: ${plan.label}") },
        text = {
            Column {
                Text(plan.pkg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.size(6.dp))
                Text("Version: ${plan.versionName ?: "?"} (${plan.versionCode})")
                if (plan.installedVersionCode != null) {
                    Text(
                        "Installed: ${plan.installedVersionName ?: "?"} (${plan.installedVersionCode})",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    buildString {
                        append("%.1f MB".format(plan.totalSize / 1_048_576.0))
                        if (plan.apks.size > 1) append(" · ${plan.apks.size} split APKs")
                        if (plan.obbs.isNotEmpty()) append(" · ${plan.obbs.size} OBB file(s)")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(8.dp))
                CheckRow("Allow downgrade", allowDowngrade) { allowDowngrade = it }
                CheckRow("Grant all requested permissions", grantAll) { grantAll = it }
                if (downgrade) {
                    Text(
                        "This is older than the installed version. Downgrading may fail or break the app's data.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (!canInstall) {
                    Text(
                        "Shizuku isn't connected yet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onInstall(allowDowngrade, grantAll) }, enabled = canInstall) { Text("Install") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
