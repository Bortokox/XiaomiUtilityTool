package io.github.bortokox.xiaomiutilitytool.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.AdMethod
import io.github.bortokox.xiaomiutilitytool.data.AdState
import io.github.bortokox.xiaomiutilitytool.data.DnsKind
import io.github.bortokox.xiaomiutilitytool.data.DnsRepository
import io.github.bortokox.xiaomiutilitytool.util.str

private val GREEN = Color(0xFF2E7D32)
private val ORANGE = Color(0xFFEF6C00)

@Composable
fun PrivacyScreen(ui: UiState, main: MainViewModel) {
    val vm: PrivacyViewModel = viewModel()
    val s by vm.state.collectAsState()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        if (s.busy) {
            val p = s.progress
            if (p != null && p.second > 0) LinearProgressIndicator(progress = { p.first.toFloat() / p.second }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        AdKillerCard(ui, s, vm, main)
        DnsCard(s, vm)
        Spacer(Modifier.size(24.dp))
    }

    s.confirm?.let { c ->
        AlertDialog(
            onDismissRequest = vm::dismissConfirm,
            title = { Text(str(R.string.dns_unreachable_title)) },
            text = { Text(str(R.string.dns_unreachable_text, c.host, c.error)) },
            confirmButton = { TextButton(onClick = { vm.setDns(c.host, force = true) }) { Text(str(R.string.dns_apply_anyway)) } },
            dismissButton = { Button(onClick = vm::dismissConfirm) { Text(str(R.string.cancel)) } },
        )
    }
    s.results?.let { ResultsListDialog(it, vm::dismissResults) }
}

@Composable
internal fun ResultsListDialog(results: List<ActionResult>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(str(R.string.ok)) } },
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

// ---------------------------------------------------------------- Ad killer

@Composable
private fun AdKillerCard(ui: UiState, s: PrivacyState, vm: PrivacyViewModel, main: MainViewModel) {
    val items = remember(ui.apps, s.revision) { vm.ads.resolve(ui.apps) }
    var selected by remember(items) {
        mutableStateOf(items.filter { it.target.recommended && it.state != AdState.OFF }.map { it.target.id }.toSet())
    }
    val dnsBlocksAds = DnsRepository.PRESETS.any { it.kind == DnsKind.ADS && it.host == s.dns?.activeHost }
    var adDns by remember { mutableStateOf(true) }

    Section(str(R.string.ad_title), str(R.string.ad_desc)) {
        if (items.isEmpty()) {
            Text(str(R.string.ad_none), style = MaterialTheme.typography.bodySmall)
            return@Section
        }
        val off = items.count { it.state == AdState.OFF }
        Text(
            str(R.string.ad_summary, off, items.size),
            color = if (off == items.size) GREEN else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.size(4.dp))
        items.forEach { item ->
            val id = item.target.id
            Row(
                Modifier.fillMaxWidth().clickable {
                    selected = if (id in selected) selected - id else selected + id
                }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = id in selected, onCheckedChange = null)
                Spacer(Modifier.size(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.target.name, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.size(6.dp))
                        when (item.state) {
                            AdState.OFF -> Badge(str(R.string.ad_state_off), GREEN)
                            AdState.PARTIAL -> Badge(str(R.string.ad_state_partial), ORANGE)
                            AdState.ON -> Badge(str(R.string.ad_state_on), MaterialTheme.colorScheme.error)
                        }
                    }
                    Text(item.target.desc, style = MaterialTheme.typography.bodySmall)
                    Text(
                        str(if (item.target.method == AdMethod.REMOVE) R.string.ad_method_remove else R.string.ad_method_block) +
                            " · " + item.apps.joinToString { it.pkg },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        if (!dnsBlocksAds) {
            Row(Modifier.fillMaxWidth().clickable { adDns = !adDns }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = adDns, onCheckedChange = null)
                Spacer(Modifier.size(8.dp))
                Text(str(R.string.ad_also_dns), style = MaterialTheme.typography.bodyMedium)
            }
        }
        val chosen = items.filter { it.target.id in selected }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { vm.applyAds(chosen, kill = true, adDns = adDns && !dnsBlocksAds) { main.reload() } },
                enabled = !s.busy && !ui.running && chosen.isNotEmpty(),
            ) { Text(str(R.string.ad_kill, chosen.size)) }
            OutlinedButton(
                onClick = { vm.applyAds(chosen, kill = false, adDns = false) { main.reload() } },
                enabled = !s.busy && !ui.running && chosen.any { it.state != AdState.ON },
            ) { Text(str(R.string.ad_bring_back)) }
        }
        Text(str(R.string.ad_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------- Private DNS

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DnsCard(s: PrivacyState, vm: PrivacyViewModel) {
    var host by remember { mutableStateOf("") }
    val d = s.dns
    Section(str(R.string.dns_title), str(R.string.dns_desc)) {
        val current = when (d?.mode) {
            null -> "…"
            "off" -> str(R.string.off)
            "opportunistic" -> str(R.string.dns_automatic)
            else -> DnsRepository.PRESETS.firstOrNull { it.host == d.host }?.let { "${it.name} (${d.host})" } ?: d.host
        }
        Text(str(R.string.current_fmt, current), fontWeight = FontWeight.Medium)
        Spacer(Modifier.size(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = d?.mode == "off", onClick = { vm.setDns(null) }, enabled = !s.busy, label = { Text(str(R.string.off)) })
            FilterChip(selected = d?.mode == "opportunistic", onClick = { vm.setDns("") }, enabled = !s.busy,
                label = { Text(str(R.string.dns_automatic)) })
        }
        DnsKind.entries.forEach { kind ->
            Text(str(kind.labelRes), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp))
            DnsRepository.PRESETS.filter { it.kind == kind }.forEach { p ->
                val active = d?.activeHost == p.host
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !s.busy && !active) { vm.setDns(p.host) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = active, onClick = null)
                    Spacer(Modifier.size(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.Medium)
                        Text(str(p.descRes), style = MaterialTheme.typography.bodySmall)
                        Text(p.host, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LatencyBadge(s, p.host)
                }
            }
        }
        Spacer(Modifier.size(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = host, onValueChange = { host = it.trim() }, singleLine = true,
                label = { Text(str(R.string.custom)) },
                placeholder = { Text("abc123.dns.nextdns.io") }, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { vm.setDns(host) }, enabled = !s.busy && DnsRepository.HOST_RE.matches(host)) {
                Text(str(R.string.set))
            }
        }
        if (host.isNotEmpty()) LatencyBadge(s, host)
        Spacer(Modifier.size(6.dp))
        OutlinedButton(onClick = vm::testAll, enabled = s.latency.values.none { it == null }) { Text(str(R.string.dns_test_all)) }
        Text(str(R.string.dns_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LatencyBadge(s: PrivacyState, host: String) {
    if (!s.latency.containsKey(host)) return
    val r = s.latency[host]
    when {
        r == null -> Badge("…", Color.Gray)
        r.isSuccess -> Badge(str(R.string.dns_ms, r.getOrThrow()), if (r.getOrThrow() < 300) GREEN else ORANGE)
        else -> Badge(str(R.string.dns_failed), MaterialTheme.colorScheme.error)
    }
}
