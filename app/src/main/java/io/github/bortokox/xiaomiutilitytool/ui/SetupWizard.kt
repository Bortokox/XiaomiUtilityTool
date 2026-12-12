package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.Action
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.AdState
import io.github.bortokox.xiaomiutilitytool.data.AppStatus
import io.github.bortokox.xiaomiutilitytool.data.CheckState
import io.github.bortokox.xiaomiutilitytool.data.DnsRepository
import io.github.bortokox.xiaomiutilitytool.data.FixKind
import io.github.bortokox.xiaomiutilitytool.data.Safety
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuState
import io.github.bortokox.xiaomiutilitytool.util.AppLanguage
import io.github.bortokox.xiaomiutilitytool.util.str

private enum class Step(val titleRes: Int, val descRes: Int, val needsShizuku: Boolean) {
    WELCOME(R.string.wz_welcome_title, R.string.wz_welcome_desc, false),
    SHIZUKU(R.string.wz_shizuku_title, R.string.wz_shizuku_desc, false),
    DEBLOAT(R.string.wz_debloat_title, R.string.wz_debloat_desc, true),
    ADS(R.string.wz_ads_title, R.string.wz_ads_desc, true),
    GOOGLE(R.string.wz_google_title, R.string.wz_google_desc, true),
    REGION(R.string.wz_region_title, R.string.wz_region_desc, true),
}

/**
 * First-run guide: language, Shizuku, a safe debloat with replacements, the ad killer,
 * Google services and region. Every step can be skipped and everything it does lands in the
 * activity log, so it can be undone.
 */
@Composable
internal fun SetupWizard(vm: MainViewModel, ui: UiState, shizuku: ShizukuState, onClose: () -> Unit) {
    var index by rememberSaveable { mutableStateOf(0) }
    val step = Step.entries[index]
    val last = index == Step.entries.lastIndex

    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        str(R.string.wz_step, index + 1, Step.entries.size),
                        Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(onClick = onClose) { Text(str(R.string.wz_skip_all)) }
                    IconButton(onClick = onClose) { Icon(Icons.Default.Close, str(R.string.close)) }
                }
                LinearProgressIndicator(
                    progress = { (index + 1f) / Step.entries.size },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (step == Step.WELCOME) AppBanner()
                    Text(str(step.titleRes), style = MaterialTheme.typography.headlineSmall)
                    Text(str(step.descRes), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.size(4.dp))
                    if (step.needsShizuku && shizuku != ShizukuState.READY) {
                        Text(str(R.string.wz_needs_shizuku), color = MaterialTheme.colorScheme.error)
                    } else when (step) {
                        Step.WELCOME -> WelcomeStep()
                        Step.SHIZUKU -> ShizukuStatusCard(shizuku, LocalContext.current)
                        Step.DEBLOAT -> DebloatStep(vm, ui)
                        Step.ADS -> AdsStep(vm, ui)
                        Step.GOOGLE -> GoogleStep(vm, ui)
                        Step.REGION -> RegionStep()
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) OutlinedButton(onClick = { index-- }) { Text(str(R.string.wz_back)) }
                    Spacer(Modifier.weight(1f))
                    val blocked = step == Step.SHIZUKU && shizuku != ShizukuState.READY
                    if (blocked) TextButton(onClick = { index++ }) { Text(str(R.string.wz_later)) }
                    Button(
                        onClick = { if (last) onClose() else index++ },
                        enabled = !blocked && !ui.running,
                    ) { Text(str(if (last) R.string.wz_finish else R.string.wz_next)) }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    val ctx = LocalContext.current
    val current = AppLanguage.current(ctx)
    Text(str(R.string.app_lang_title), fontWeight = FontWeight.Medium)
    AppLanguage.OPTIONS.forEach { (tag, name) ->
        Row(
            Modifier.fillMaxWidth().clickable {
                if (tag != current) (ctx as? Activity)?.let { AppLanguage.set(it, tag) }
            }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = tag == current, onClick = null)
            Spacer(Modifier.width(10.dp))
            Text(name ?: str(R.string.app_lang_system))
        }
    }
    Spacer(Modifier.size(6.dp))
    Text(str(R.string.wz_welcome_undo), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun CheckLine(checked: Boolean, title: String, detail: String?, detailColor: Color? = null, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = detailColor ?: MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Summary(results: List<ActionResult>) {
    val ok = results.count { it.ok }
    Text(
        str(R.string.wz_done_summary, ok, results.size),
        color = if (ok == results.size) Color(0xFF2E7D32) else Color(0xFFEF6C00),
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun DebloatStep(vm: MainViewModel, ui: UiState) {
    val candidates = remember(ui.apps) {
        ui.apps.filter {
            it.bloat?.safety == Safety.RECOMMENDED && it.status == AppStatus.INSTALLED && !it.isProtected
        }
    }
    var chosen by remember(candidates.size) { mutableStateOf(candidates.map { it.pkg }.toSet()) }
    var done by remember { mutableStateOf<List<ActionResult>?>(null) }

    if (ui.loading && ui.apps.isEmpty()) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    done?.let { Summary(it) }
    ui.suggestions?.let {
        Text(str(R.string.rep_title), style = MaterialTheme.typography.titleMedium)
        Text(str(R.string.rep_intro), style = MaterialTheme.typography.bodySmall)
        SuggestionList(it)
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
    }
    if (candidates.isEmpty()) {
        Text(str(R.string.wz_debloat_none), color = Color(0xFF2E7D32))
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(str(R.string.wz_selected, chosen.size, candidates.size), Modifier.weight(1f))
        TextButton(onClick = {
            chosen = if (chosen.size == candidates.size) emptySet() else candidates.map { it.pkg }.toSet()
        }) { Text(str(if (chosen.size == candidates.size) R.string.wz_none else R.string.wz_all)) }
    }
    if (ui.running) {
        val p = ui.progress
        if (p != null && p.second > 0) LinearProgressIndicator(progress = { p.first.toFloat() / p.second }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    Button(
        onClick = {
            vm.runOn(candidates.filter { it.pkg in chosen }, Action.REMOVE) { done = it }
        },
        enabled = chosen.isNotEmpty() && !ui.running,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(str(R.string.wz_remove_n, chosen.size)) }
    candidates.forEach { a ->
        CheckLine(a.pkg in chosen, a.label, removalImpact(a), impactColor(a)) {
            chosen = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg
        }
    }
}

@Composable
private fun AdsStep(main: MainViewModel, ui: UiState) {
    val pvm: PrivacyViewModel = viewModel()
    val ps by pvm.state.collectAsState()
    val items = remember(ui.apps, ps.revision) {
        pvm.ads.resolve(ui.apps).filter { it.target.recommended }
    }
    val todo = items.filter { it.state != AdState.OFF }
    var chosen by remember(todo.size) { mutableStateOf(todo.map { it.target.id }.toSet()) }
    var adDns by rememberSaveable { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { pvm.dismissResults() } }

    ps.results?.let { Summary(it) }
    if (ps.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (todo.isEmpty()) Text(str(R.string.wz_ads_none), color = Color(0xFF2E7D32))
    todo.forEach { item ->
        CheckLine(item.target.id in chosen, item.target.name, item.target.desc) {
            chosen = if (item.target.id in chosen) chosen - item.target.id else chosen + item.target.id
        }
    }
    val dnsOn = ps.dns?.activeHost == DnsRepository.AD_BLOCKING_DEFAULT
    if (!dnsOn) CheckLine(adDns, str(R.string.wz_ads_dns), str(R.string.wz_ads_dns_desc)) { adDns = !adDns }
    LaunchedEffect(Unit) { pvm.loadDns() }
    Button(
        onClick = {
            pvm.applyAds(todo.filter { it.target.id in chosen }, kill = true, adDns = adDns && !dnsOn) { main.reload() }
        },
        enabled = !ps.busy && (chosen.any { id -> todo.any { it.target.id == id } } || (adDns && !dnsOn)),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(str(R.string.wz_ads_apply)) }
}

@Composable
private fun GoogleStep(main: MainViewModel, ui: UiState) {
    val gvm: GlobalViewModel = viewModel()
    val gs by gvm.state.collectAsState()
    LaunchedEffect(ui.apps) { gvm.runChecks(ui.apps) }
    val notifApps = remember(ui.apps) { gvm.repo.notificationApps(ui.apps) }
    DisposableEffect(Unit) { onDispose { gvm.dismissResults() } }

    gs.results?.let { Summary(it) }
    if (gs.busy || gs.checksLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
    val checks = gs.checks
    if (checks != null) {
        val ok = checks.count { it.state == CheckState.OK }
        Text(str(R.string.gc_summary, ok, checks.size), fontWeight = FontWeight.Medium)
        checks.filter { it.state != CheckState.OK }.forEach { c ->
            Text("• " + str(c.id.titleRes) + if (c.id.fix != FixKind.AUTO) " " + str(R.string.wz_manual) else "",
                style = MaterialTheme.typography.bodySmall)
        }
        val fixable = checks.any { it.fixable && it.state != CheckState.OK && it.id.fix == FixKind.AUTO }
        Button(
            onClick = {
                gvm.fixChecks(ui.apps, null) { main.reload() }
            },
            enabled = fixable && !gs.busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(str(R.string.wz_google_fix)) }
    }
    if (notifApps.isNotEmpty()) {
        Spacer(Modifier.size(6.dp))
        Text(str(R.string.gl_notif_title), style = MaterialTheme.typography.titleSmall)
        Text(notifApps.joinToString { it.label }, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            onClick = {
                gvm.fixNotifications(notifApps, true)
            },
            enabled = !gs.busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(str(R.string.gl_notif_fix, notifApps.size)) }
    }
}

@Composable
private fun RegionStep() {
    val gvm: GlobalViewModel = viewModel()
    val gs by gvm.state.collectAsState()
    if (gs.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    DisposableEffect(Unit) { onDispose { gvm.dismissResults() } }
    RegionContent(gs, gvm)
    gs.results?.let { Summary(it) }
}
