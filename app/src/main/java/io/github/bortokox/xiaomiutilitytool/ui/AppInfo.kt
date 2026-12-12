package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.Replacements
import io.github.bortokox.xiaomiutilitytool.data.Safety
import io.github.bortokox.xiaomiutilitytool.util.AppLanguage
import io.github.bortokox.xiaomiutilitytool.util.str

/** What removing [app] causes: from the curated list, or a general note for unknown apps. */
internal fun removalImpact(app: AppItem): String = when {
    app.isProtected -> str(R.string.imp_protected)
    app.bloat?.impact != null -> app.bloat.impact!!
    app.bloat != null -> app.bloat.safety.help
    app.isSystem -> str(R.string.imp_unknown_system)
    else -> str(R.string.imp_user_app)
}

/** Colour of the impact text: how much removing the app can hurt. */
internal fun impactColor(app: AppItem): Color = when {
    app.isProtected -> Color.Gray
    app.bloat == null && app.isSystem -> Color(0xFFC62828)
    app.bloat == null -> Color(0xFF2E7D32)
    else -> when (app.bloat.safety) {
        Safety.RECOMMENDED -> Color(0xFF2E7D32)
        Safety.ADVANCED -> Color(0xFFEF6C00)
        Safety.EXPERT, Safety.UNSAFE -> Color(0xFFC62828)
    }
}

@Composable
internal fun AppInfoDialog(app: AppItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.bloat?.name?.takeIf { it != app.pkg } ?: app.label) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(app.pkg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.size(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    app.bloat?.let {
                        Badge(it.safety.label, safetyColor(it.safety))
                        Badge(it.category.label, MaterialTheme.colorScheme.primary)
                    }
                    Badge(str(if (app.isSystem) R.string.info_system_app else R.string.info_user_app), Color.Gray)
                }
                app.bloat?.let {
                    Heading(str(R.string.info_what))
                    Text(it.description, style = MaterialTheme.typography.bodyMedium)
                }
                Heading(str(R.string.info_if_removed))
                Text(removalImpact(app), style = MaterialTheme.typography.bodyMedium, color = impactColor(app))
                app.bloat?.let {
                    Spacer(Modifier.size(4.dp))
                    Text(it.safety.help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val alts = remember(app.pkg) { Replacements.forPackage(ctx, app.pkg) }
                if (alts.isNotEmpty()) {
                    Heading(str(R.string.rep_heading))
                    alts.forEach { AlternativeRow(it) }
                }
                if (!app.isProtected) {
                    Heading(str(R.string.info_undo))
                    Text(str(R.string.info_undo_text), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(str(R.string.ok)) } },
        dismissButton = {
            TextButton(onClick = {
                runCatching {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode("\"${app.pkg}\" remove")))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }) { Text(str(R.string.info_search)) }
        },
    )
}

@Composable
private fun Heading(text: String) {
    Spacer(Modifier.size(10.dp))
    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
}

/** App interface language: System / English / Polski. */
@Composable
internal fun AppLanguageDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val current = AppLanguage.current(ctx)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.app_lang_title)) },
        text = {
            Column {
                AppLanguage.OPTIONS.forEach { (tag, name) ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            onDismiss()
                            if (tag != current) (ctx as? Activity)?.let { AppLanguage.set(it, tag) }
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = tag == current, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        Text(name ?: str(R.string.app_lang_system), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(str(R.string.app_lang_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}
