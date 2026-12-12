package io.github.bortokox.xiaomiutilitytool.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.Alternative
import io.github.bortokox.xiaomiutilitytool.data.Suggestion
import io.github.bortokox.xiaomiutilitytool.data.Replacements
import io.github.bortokox.xiaomiutilitytool.util.str

/** One alternative with a button that opens it on Google Play. */
@Composable
internal fun AlternativeRow(alt: Alternative) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(alt.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        FilledTonalButton(onClick = { Replacements.open(ctx, alt.pkg) }) {
            Icon(Icons.Default.Shop, null, Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text(str(R.string.rep_get))
        }
    }
}

/** The suggestions themselves, for the dialog and the setup wizard. */
@Composable
internal fun SuggestionList(suggestions: List<Suggestion>) {
    suggestions.forEach { s ->
        Text(str(R.string.rep_instead_of, s.forName), style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp))
        s.alternatives.forEach { AlternativeRow(it) }
    }
}

/** Shown after removing apps that have a global replacement the user doesn't have yet. */
@Composable
internal fun SuggestionsDialog(suggestions: List<Suggestion>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.rep_title)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(str(R.string.rep_intro), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                SuggestionList(suggestions)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(str(R.string.rep_done)) } },
    )
}
