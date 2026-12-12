package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bortokox.xiaomiutilitytool.data.Action
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.AppRepository
import io.github.bortokox.xiaomiutilitytool.data.AppStatus
import io.github.bortokox.xiaomiutilitytool.data.ApkInstaller
import io.github.bortokox.xiaomiutilitytool.data.Backup
import io.github.bortokox.xiaomiutilitytool.data.InstallPlan
import io.github.bortokox.xiaomiutilitytool.data.PermChange
import io.github.bortokox.xiaomiutilitytool.data.PermGroup
import io.github.bortokox.xiaomiutilitytool.data.PermState
import io.github.bortokox.xiaomiutilitytool.data.PermissionRepository
import io.github.bortokox.xiaomiutilitytool.data.LanguageRepository
import io.github.bortokox.xiaomiutilitytool.data.RestorePlan
import io.github.bortokox.xiaomiutilitytool.data.PowerOption
import io.github.bortokox.xiaomiutilitytool.data.PowerRepository
import io.github.bortokox.xiaomiutilitytool.data.PowerStatus
import io.github.bortokox.xiaomiutilitytool.data.Safety
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val title: String) { BLOAT("Bloatware"), ALL("All apps"), REMOVED("Removed"), POWER("Whitelist"), LANGUAGE("Language"), PERMS("Permissions") }

data class UiState(
    val apps: List<AppItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val tab: Tab = Tab.BLOAT,
    val query: String = "",
    val safetyFilter: Set<Safety> = setOf(Safety.RECOMMENDED, Safety.ADVANCED),
    val showSystemOnly: Boolean = true,
    val selected: Set<String> = emptySet(),
    val running: Boolean = false,
    val progress: Pair<Int, Int>? = null,
    val lastResults: List<ActionResult>? = null,
    val power: Map<String, PowerStatus> = emptyMap(),
    val powerLoading: Boolean = false,
    val powerIncludeSystem: Boolean = false,
    /** pkg -> "" (system default) or BCP-47 tags. */
    val appLocales: Map<String, String> = emptyMap(),
    val langLoading: Boolean = false,
    val perms: Map<String, Map<PermGroup, PermState>> = emptyMap(),
    val permsLoading: Boolean = false,
    val installPlan: InstallPlan? = null,
    val restorePlan: RestorePlan? = null,
    val message: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepository(app)
    val powerRepo = PowerRepository(repo.userId)
    val langRepo = LanguageRepository(app, repo.userId)
    val permRepo = PermissionRepository(app, repo.userId)
    private val installer = ApkInstaller(app, repo.userId)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui
    val shizuku: StateFlow<ShizukuState> = ShizukuShell.state

    init {
        viewModelScope.launch {
            ShizukuShell.state.collect { if (it == ShizukuState.READY) reload() }
        }
    }

    fun reload() = viewModelScope.launch {
        if (ShizukuShell.state.value != ShizukuState.READY) return@launch
        _ui.update { it.copy(loading = true, error = null) }
        runCatching { repo.loadApps() }
            .onSuccess { apps ->
                _ui.update { s ->
                    val existing = apps.map { it.pkg }.toSet()
                    s.copy(apps = apps, loading = false, selected = s.selected intersect existing)
                }
                if (_ui.value.tab == Tab.POWER) loadPower()
                if (_ui.value.tab == Tab.LANGUAGE) loadLanguages()
                if (_ui.value.tab == Tab.PERMS) loadPerms()
            }
            .onFailure { t -> _ui.update { it.copy(loading = false, error = t.message ?: t.toString()) } }
    }

    fun setTab(t: Tab) {
        _ui.update { it.copy(tab = t, selected = emptySet()) }
        if (t == Tab.POWER) loadPower()
        if (t == Tab.LANGUAGE) loadLanguages()
        if (t == Tab.PERMS) loadPerms()
    }

    /** "Include system apps" chip, shared by the Whitelist and Language tabs. */
    fun togglePowerSystem() {
        _ui.update { it.copy(powerIncludeSystem = !it.powerIncludeSystem, selected = emptySet()) }
        when (_ui.value.tab) {
            Tab.LANGUAGE -> loadLanguages()
            Tab.PERMS -> loadPerms()
            else -> loadPower()
        }
    }

    fun loadLanguages() = viewModelScope.launch {
        if (!langRepo.supported) return@launch
        val pkgs = powerCandidates(_ui.value).map { it.pkg }
        if (pkgs.isEmpty()) return@launch
        _ui.update { it.copy(langLoading = true) }
        runCatching { langRepo.load(pkgs) }
            .onSuccess { m -> _ui.update { it.copy(appLocales = it.appLocales + m, langLoading = false) } }
            .onFailure { t -> _ui.update { it.copy(langLoading = false, error = t.message ?: t.toString()) } }
    }

    // ---------------- Permissions ----------------

    fun loadPerms() = viewModelScope.launch {
        val pkgs = powerCandidates(_ui.value).map { it.pkg }
        if (pkgs.isEmpty()) return@launch
        _ui.update { it.copy(permsLoading = true) }
        runCatching { permRepo.load(pkgs) }
            .onSuccess { m -> _ui.update { it.copy(perms = it.perms + m, permsLoading = false) } }
            .onFailure { t -> _ui.update { it.copy(permsLoading = false, error = t.message ?: t.toString()) } }
    }

    fun runPerms(changes: Map<PermGroup, PermChange>) = viewModelScope.launch {
        val pkgs = _ui.value.selected.toList()
        if (pkgs.isEmpty() || changes.values.all { it == PermChange.KEEP }) return@launch
        _ui.update { it.copy(running = true, progress = 0 to pkgs.size) }
        val results = mutableListOf<ActionResult>()
        pkgs.forEachIndexed { i, p ->
            results += permRepo.apply(p, changes)
            _ui.update { it.copy(progress = (i + 1) to pkgs.size) }
        }
        _ui.update { it.copy(running = false, progress = null, selected = emptySet(), lastResults = results) }
        loadPerms()
    }

    // ---------------- APK installer ----------------

    fun prepareInstall(uris: List<android.net.Uri>) = viewModelScope.launch {
        _ui.update { it.copy(running = true) }
        runCatching { installer.prepare(uris) }
            .onSuccess { plan -> _ui.update { it.copy(running = false, installPlan = plan) } }
            .onFailure { t ->
                installer.cleanup()
                _ui.update { it.copy(running = false, message = "Can't install: ${t.message ?: t}") }
            }
    }

    fun cancelInstall() {
        installer.cleanup()
        _ui.update { it.copy(installPlan = null) }
    }

    fun runInstall(plan: InstallPlan, allowDowngrade: Boolean, grantAll: Boolean) = viewModelScope.launch {
        _ui.update { it.copy(installPlan = null, running = true) }
        val result = installer.install(plan, allowDowngrade, grantAll)
        _ui.update { it.copy(running = false, lastResults = listOf(result)) }
        reload()
    }

    /** [tag] null = reset to the system language. */
    fun runSetLanguage(tag: String?) = viewModelScope.launch {
        val pkgs = _ui.value.selected.toList()
        if (pkgs.isEmpty()) return@launch
        _ui.update { it.copy(running = true, progress = 0 to pkgs.size) }
        val results = mutableListOf<ActionResult>()
        pkgs.forEach { p ->
            results += langRepo.set(p, tag)
            _ui.update { it.copy(progress = results.size to pkgs.size) }
        }
        _ui.update { it.copy(running = false, progress = null, selected = emptySet(), lastResults = results) }
        loadLanguages()
    }

    /** Current language of every installed app (system apps included: on CN ROMs they matter most). */
    private suspend fun loadBackupLanguages(): Map<String, String> {
        if (!langRepo.supported) return emptyMap()
        val s = _ui.value
        val pkgs = s.apps.filter { it.status != AppStatus.REMOVED }.map { it.pkg }
        val m = s.appLocales + langRepo.load(pkgs)
        _ui.update { it.copy(appLocales = m) }
        return m
    }

    private fun powerCandidates(s: UiState) =
        s.apps.filter { it.status != AppStatus.REMOVED && (s.powerIncludeSystem || !it.isSystem) }

    fun loadPower() = viewModelScope.launch {
        val pkgs = powerCandidates(_ui.value).map { it.pkg }
        if (pkgs.isEmpty()) return@launch
        _ui.update { it.copy(powerLoading = true) }
        runCatching { powerRepo.load(pkgs) }
            .onSuccess { m -> _ui.update { it.copy(power = it.power + m, powerLoading = false) } }
            .onFailure { t -> _ui.update { it.copy(powerLoading = false, error = t.message ?: t.toString()) } }
    }

    fun runPower(options: Set<PowerOption>, enable: Boolean) = viewModelScope.launch {
        val pkgs = _ui.value.selected.toList()
        if (pkgs.isEmpty() || options.isEmpty()) return@launch
        val total = pkgs.size * options.size
        _ui.update { it.copy(running = true, progress = 0 to total) }
        val results = mutableListOf<ActionResult>()
        pkgs.forEach { p ->
            options.sortedBy { it.ordinal }.forEach { o ->
                results += powerRepo.apply(p, o, enable)
                _ui.update { it.copy(progress = results.size to total) }
            }
        }
        _ui.update { it.copy(running = false, progress = null, selected = emptySet(), lastResults = results) }
        loadPower()
    }
    fun setQuery(q: String) = _ui.update { it.copy(query = q) }
    fun toggleSafety(s: Safety) = _ui.update {
        it.copy(safetyFilter = if (s in it.safetyFilter) it.safetyFilter - s else it.safetyFilter + s)
    }
    fun toggleSystemOnly() = _ui.update { it.copy(showSystemOnly = !it.showSystemOnly) }

    fun toggle(pkg: String) = _ui.update {
        it.copy(selected = if (pkg in it.selected) it.selected - pkg else it.selected + pkg)
    }
    fun clearSelection() = _ui.update { it.copy(selected = emptySet()) }
    fun selectAll(items: List<AppItem>) = _ui.update {
        val pick = if (it.tab in setOf(Tab.POWER, Tab.LANGUAGE, Tab.PERMS)) items else items.filter { a -> !a.isProtected }
        it.copy(selected = it.selected + pick.map { a -> a.pkg })
    }
    fun dismissResults() = _ui.update { it.copy(lastResults = null) }
    fun dismissMessage() = _ui.update { it.copy(message = null) }
    fun dismissRestore() = _ui.update { it.copy(restorePlan = null) }

    // ---------------- Backup & restore ----------------

    /** Status of every installed app, so backups include settings of system apps too. */
    private suspend fun loadAllPower(): Map<String, PowerStatus> {
        val pkgs = _ui.value.apps.filter { it.status != AppStatus.REMOVED }.map { it.pkg }
        val m = powerRepo.load(pkgs)
        _ui.update { it.copy(power = it.power + m) }
        return m
    }

    fun backupFileName(): String =
        "xiaomi-utility-tool-" + java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
            .format(java.util.Date()) + ".json"

    fun writeBackup(uri: Uri) = viewModelScope.launch {
        _ui.update { it.copy(running = true) }
        val msg = runCatching {
            val backup = Backup.create(_ui.value.apps, loadAllPower(), loadBackupLanguages())
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri)!!.use {
                    it.write(backup.toJson().toByteArray())
                }
            }
            "Backup saved: ${backup.removed.size} removed, ${backup.disabled.size} disabled, " +
                "${backup.power.size} apps with whitelist settings, ${backup.languages.size} app languages."
        }.getOrElse { "Backup failed: ${it.message ?: it}" }
        _ui.update { it.copy(running = false, message = msg) }
    }

    fun readBackup(uri: Uri) = viewModelScope.launch {
        _ui.update { it.copy(running = true) }
        runCatching {
            val text = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)!!.use {
                    it.readBytes().toString(Charsets.UTF_8)
                }
            }
            val backup = Backup.parse(text)
            RestorePlan.build(backup, _ui.value.apps, loadAllPower(), loadBackupLanguages())
        }.onSuccess { plan ->
            _ui.update {
                if (plan.isEmpty) it.copy(running = false, message = "Nothing to restore. This phone already matches the backup" +
                    (if (plan.skipped > 0) " (${plan.skipped} packages not on this phone)." else "."))
                else it.copy(running = false, restorePlan = plan)
            }
        }.onFailure { t ->
            _ui.update { it.copy(running = false, message = "Restore failed: ${t.message ?: t}") }
        }
    }

    fun runRestore(plan: RestorePlan, remove: Boolean, disable: Boolean, power: Boolean, languages: Boolean) = viewModelScope.launch {
        val steps = mutableListOf<suspend () -> ActionResult>()
        if (remove) plan.toRemove.forEach { a -> steps += { repo.apply(a, Action.REMOVE) } }
        if (disable) plan.toDisable.forEach { a -> steps += { repo.apply(a, Action.DISABLE) } }
        if (languages) plan.languages.forEach { (a, tag) -> steps += { langRepo.set(a.pkg, tag) } }
        if (power) plan.power.forEach { (a, opts) ->
            opts.sortedBy { it.ordinal }.forEach { o -> steps += { powerRepo.apply(a.pkg, o, true) } }
        }
        _ui.update { it.copy(restorePlan = null, running = true, progress = 0 to steps.size) }
        val results = mutableListOf<ActionResult>()
        steps.forEach { step ->
            results += step()
            _ui.update { it.copy(progress = results.size to steps.size) }
        }
        _ui.update { it.copy(running = false, progress = null, lastResults = results) }
        reload()
    }

    fun visible(s: UiState): List<AppItem> {
        val q = s.query.trim().lowercase()
        return s.apps.asSequence()
            .filter { a ->
                when (s.tab) {
                    Tab.BLOAT -> a.bloat != null && a.status == AppStatus.INSTALLED &&
                        a.bloat.safety in s.safetyFilter
                    Tab.ALL -> a.status != AppStatus.REMOVED && (!s.showSystemOnly || a.isSystem)
                    Tab.REMOVED -> a.status != AppStatus.INSTALLED
                    Tab.POWER, Tab.LANGUAGE, Tab.PERMS -> a.status != AppStatus.REMOVED && (s.powerIncludeSystem || !a.isSystem)
                }
            }
            .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }
            .toList()
    }

    fun run(action: Action) = viewModelScope.launch {
        val s = _ui.value
        val targets = s.apps.filter { it.pkg in s.selected }
        if (targets.isEmpty()) return@launch
        _ui.update { it.copy(running = true, progress = 0 to targets.size) }
        val results = mutableListOf<ActionResult>()
        targets.forEachIndexed { i, item ->
            results += repo.apply(item, action)
            _ui.update { it.copy(progress = (i + 1) to targets.size) }
        }
        _ui.update { it.copy(running = false, progress = null, selected = emptySet(), lastResults = results) }
        reload()
    }

    fun restoreScriptForRemoved(): String =
        repo.restoreScript(_ui.value.apps.filter { it.status != AppStatus.INSTALLED }.map { it.pkg })
}
