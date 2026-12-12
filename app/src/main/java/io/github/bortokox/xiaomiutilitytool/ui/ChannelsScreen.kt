package io.github.bortokox.xiaomiutilitytool.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.AppChannels
import io.github.bortokox.xiaomiutilitytool.data.Channel
import io.github.bortokox.xiaomiutilitytool.util.str

@Composable
fun ChannelsScreen(ui: UiState) {
    val vm: ChannelsViewModel = viewModel()
    val s by vm.state.collectAsState()
    LaunchedEffect(ui.apps) { vm.load(ui.apps) }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val visible = remember(s) { vm.visible(s) }
    val promo = remember(s) { vm.promoOn(s) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            OutlinedTextField(
                value = s.query, onValueChange = vm::setQuery, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (s.query.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Default.Clear, str(R.string.clear)) }
                },
                placeholder = { Text(str(R.string.ch_search)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = s.chineseOnly, onClick = { vm.setChineseOnly(!s.chineseOnly) }, label = { Text(str(R.string.ch_filter_chinese)) })
                FilterChip(selected = s.promoOnly, onClick = { vm.setPromoOnly(!s.promoOnly) }, label = { Text(str(R.string.ch_filter_promo)) })
                FilterChip(selected = false, onClick = { vm.load(ui.apps, force = true) }, enabled = !s.loading,
                    label = { Text(str(R.string.ch_reload)) })
            }
            if (promo.isNotEmpty()) {
                Button(onClick = { vm.setMuted(promo, true) }, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.NotificationsOff, null)
                    Spacer(Modifier.size(8.dp))
                    Text(str(R.string.ch_mute_promo, promo.size))
                }
            }
        }
        if (s.busy || (s.loading && s.apps.isNotEmpty())) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))

        when {
            s.loading && s.apps.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.size(8.dp))
                    Text(str(R.string.ch_loading), style = MaterialTheme.typography.bodySmall)
                }
            }
            s.error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(s.error ?: "", color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            s.loaded && visible.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(str(R.string.ch_empty), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(visible, key = { it.app.pkg }) { a ->
                    val open = expanded[a.app.pkg] ?: (visible.size <= 3)
                    AppHeader(a, open) { expanded[a.app.pkg] = !open }
                    if (open) {
                        a.channels.forEach { c -> ChannelRow(a, c, s, vm) }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(
                                onClick = { vm.setMuted(a.channels.filter { !it.muted }.map { a.app to it }, true) },
                                enabled = !s.busy && a.channels.any { !it.muted },
                            ) { Text(str(R.string.ch_mute_all)) }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    s.results?.let { ResultsListDialog(it, vm::dismissResults) }
}

@Composable
private fun AppHeader(a: AppChannels, open: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(a.app.label, fontWeight = FontWeight.Medium)
            Text(
                str(R.string.ch_count, a.channels.size, a.channels.count { it.muted }),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val promo = a.channels.count { it.promotional && !it.muted }
        if (promo > 0) Badge(str(R.string.ch_promo_count, promo), Color(0xFFEF6C00))
        Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
    }
}

@Composable
private fun ChannelRow(a: AppChannels, c: Channel, s: ChannelsState, vm: ChannelsViewModel) {
    val name = c.name.ifBlank { c.id }
    val translated = s.translations[c.name]
    val desc = c.desc.takeIf { it.isNotBlank() }?.let { s.translations[it] ?: it }
    Row(
        Modifier.fillMaxWidth().clickable { vm.open(a.app.pkg, c.id) }.padding(start = 28.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(translated ?: name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                if (c.promotional) {
                    Spacer(Modifier.size(6.dp))
                    Badge(str(R.string.ch_promo), Color(0xFFEF6C00))
                }
            }
            if (translated != null) {
                Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            desc?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2) }
            Text(
                importanceLabel(c.importance) + " · " + c.id,
                style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        Switch(checked = !c.muted, onCheckedChange = { on -> vm.setMuted(listOf(a.app to c), !on) }, enabled = !s.busy)
    }
}

private fun importanceLabel(i: Int) = str(
    when (i) {
        0 -> R.string.ch_imp_off
        1 -> R.string.ch_imp_min
        2 -> R.string.ch_imp_low
        3 -> R.string.ch_imp_default
        else -> R.string.ch_imp_high
    }
)
