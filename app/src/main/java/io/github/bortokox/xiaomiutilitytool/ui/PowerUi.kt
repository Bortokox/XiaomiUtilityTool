package io.github.bortokox.xiaomiutilitytool.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.PowerOption
import io.github.bortokox.xiaomiutilitytool.data.PowerStatus

private val On = Color(0xFF2E7D32)
private val Off = Color(0xFF9E9E9E)
private val Unknown = Color(0xFFEF6C00)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PowerRow(app: AppItem, status: PowerStatus?, selected: Boolean, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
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
                if (status == null) {
                    Badge("…", Off)
                } else {
                    Flag("Whitelist", status.whitelisted)
                    Flag("Autostart", status.autostart)
                    Flag("No restrictions", status.noRestrictions)
                    Flag("Locked", status.lockedInRecents)
                }
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.Settings, "System settings") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("MIUI battery saver") },
                    onClick = { menu = false; openMiuiBattery(ctx, app) },
                )
                DropdownMenuItem(
                    text = { Text("Autostart settings") },
                    onClick = { menu = false; openAutostart(ctx, app.pkg) },
                )
                DropdownMenuItem(
                    text = { Text("App info") },
                    onClick = { menu = false; openAppInfo(ctx, app.pkg) },
                )
            }
        }
    }
}

@Composable
private fun Flag(name: String, value: Boolean?) {
    when (value) {
        true -> Badge("✓ $name", On)
        false -> Badge("✗ $name", Off)
        null -> Badge("? $name", Unknown)
    }
}

@Composable
fun PowerDialog(count: Int, onApply: (Set<PowerOption>, Boolean) -> Unit, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(PowerOption.entries.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure $count app(s)") },
        text = {
            Column {
                PowerOption.entries.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            chosen = if (o in chosen) chosen - o else chosen + o
                        }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = o in chosen, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(o.label, fontWeight = FontWeight.Medium)
                            Text(o.help, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    "If Autostart or MIUI battery changes fail, turn on \"USB debugging (Security settings)\" in " +
                        "Developer options, restart Shizuku, or use the ⚙ button to set it in Xiaomi's settings.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onApply(chosen, true) }, enabled = chosen.isNotEmpty()) { Text("Enable") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                OutlinedButton(onClick = { onApply(chosen, false) }, enabled = chosen.isNotEmpty()) { Text("Revert") }
            }
        },
    )
}

private fun tryStart(ctx: Context, vararg intents: Intent): Boolean {
    for (i in intents) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    Toast.makeText(ctx, "Settings page not available", Toast.LENGTH_SHORT).show()
    return false
}

private fun appInfoIntent(pkg: String) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))

fun openAppInfo(ctx: Context, pkg: String) = tryStart(ctx, appInfoIntent(pkg))

fun openMiuiBattery(ctx: Context, app: AppItem) = tryStart(
    ctx,
    Intent().setComponent(
        ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
    ).putExtra("package_name", app.pkg).putExtra("package_label", app.label),
    appInfoIntent(app.pkg),
)

fun openAutostart(ctx: Context, pkg: String) = tryStart(
    ctx,
    Intent().setComponent(
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
    ),
    appInfoIntent(pkg),
)
