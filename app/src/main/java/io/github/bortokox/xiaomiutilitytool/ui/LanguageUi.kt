package io.github.bortokox.xiaomiutilitytool.ui

import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.github.bortokox.xiaomiutilitytool.data.Language
import io.github.bortokox.xiaomiutilitytool.data.LanguageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LanguageRow(app: AppItem, locales: String?, selected: Boolean, onToggle: () -> Unit) {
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
        }
        Spacer(Modifier.width(8.dp))
        when {
            locales == null -> Badge("…", Color.Gray)
            locales.isBlank() -> Badge(str(R.string.lang_system_default), Color.Gray)
            else -> Badge(Language.describe(locales), Color(0xFF1565C0))
        }
    }
}

/**
 * Pick a language for the selected apps. For each language it shows whether the selected
 * apps include a translation (checked in the background).
 */
@Composable
fun LanguageDialog(
    pkgs: List<String>,
    repo: LanguageRepository,
    onApply: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var choice by remember { mutableStateOf<String?>(null) }   // null = system default
    var picked by remember { mutableStateOf(false) }
    var onlySupported by remember { mutableStateOf(false) }
    // tag -> number of selected apps without that translation; null while loading
    var missing by remember { mutableStateOf<Map<String, Int>?>(null) }
    var unknownApps by remember { mutableStateOf(0) }

    LaunchedEffect(pkgs) {
        withContext(Dispatchers.IO) {
            val known = pkgs.filter { repo.supportedLanguages(it) != null }
            unknownApps = pkgs.size - known.size
            missing = Language.ALL.associate { l ->
                l.tag to known.count { repo.likelySupports(it, l.tag) == false }
            }
        }
    }

    val shown = Language.ALL.filter { l ->
        val q = query.trim()
        (q.isEmpty() || l.localName.contains(q, true) || l.nativeName.contains(q, true) || l.tag.contains(q, true)) &&
            (!onlySupported || (missing?.get(l.tag) ?: 0) == 0)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.lang_title, pkgs.size)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text(str(R.string.lang_search)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth().clickable { onlySupported = !onlySupported },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = onlySupported, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(str(R.string.lang_only_included), style = MaterialTheme.typography.bodySmall)
                }
                if (missing == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (unknownApps > 0) {
                    Text(
                        str(R.string.lang_unknown, unknownApps),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                LazyColumn(Modifier.fillMaxWidth().height(340.dp)) {
                    item {
                        LangOption(
                            title = str(R.string.lang_system_default),
                            subtitle = str(R.string.lang_follow_phone),
                            selected = picked && choice == null,
                            note = null,
                        ) { choice = null; picked = true }
                    }
                    items(shown, key = { it.tag }) { l ->
                        val miss = missing?.get(l.tag)
                        LangOption(
                            title = l.localName,
                            subtitle = "${l.nativeName} · ${l.tag}",
                            selected = picked && choice == l.tag,
                            note = when {
                                miss == null -> null
                                miss == 0 -> "✓" to Color(0xFF2E7D32)
                                pkgs.size == 1 -> str(R.string.lang_no_translation) to Color(0xFFEF6C00)
                                else -> str(R.string.lang_missing_in, miss) to Color(0xFFEF6C00)
                            },
                        ) { choice = l.tag; picked = true }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(choice) }, enabled = picked) { Text(str(R.string.apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

@Composable
private fun LangOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    note: Pair<String, Color>?,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        note?.let { (t, c) -> Badge(t, c) }
    }
}
