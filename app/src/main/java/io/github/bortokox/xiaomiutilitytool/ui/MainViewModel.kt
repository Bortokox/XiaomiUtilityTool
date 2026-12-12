package io.github.bortokox.xiaomiutilitytool.ui

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.util.str
import io.github.bortokox.xiaomiutilitytool.R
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
import io.github.bortokox.xiaomiutilitytool.data.BloatEntry
import io.github.bortokox.xiaomiutilitytool.data.Category
import io.github.bortokox.xiaomiutilitytool.data.FirewallRepository
import io.github.bortokox.xiaomiutilitytool.data.HiddenSetting
import io.github.bortokox.xiaomiutilitytool.data.KeyboardInfo
import io.github.bortokox.xiaomiutilitytool.data.OnlineBloatList
import io.github.bortokox.xiaomiutilitytool.data.RoleInfo
import io.github.bortokox.xiaomiutilitytool.data.ToolsRepository
import io.github.bortokox.xiaomiutilitytool.data.TweakState
import io.github.bortokox.xiaomiutilitytool.data.UpdateChecker
import io.github.bortokox.xiaomiutilitytool.data.UpdateInfo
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

enum class Tab(@StringRes private val titleRes: Int) {
    BLOAT(R.string.tab_bloat), ALL(R.string.tab_all), REMOVED(R.string.tab_removed), POWER(R.string.tab_power),
    LANGUAGE(R.string.tab_language), PERMS(R.string.tab_perms), TOOLS(R.string.tab_tools),
    TRANSLATE(R.string.tab_translate), GLOBAL(R.string.tab_global),
    ;

    val title: String get() = str(titleRes)
}

/** One-tap selections on the Bloatware tab. */
enum class Preset(@StringRes private val labelRes: Int, @StringRes private val helpRes: Int) {
    SAFE(R.string.preset_safe, R.string.preset_safe_help),
    BALANCED(R.string.preset_balanced, R.string.preset_balanced_help),
    AGGRESSIVE(R.string.preset_aggressive, R.string.preset_aggressive_help),
    ;

    val label: String get() = str(labelRes)
    val help: String get() = str(helpRes)

    fun matches(e: BloatEntry): Boolean = when (this) {
        SAFE -> e.safety == Safety.RECOMMENDED
        BALANCED -> e.safety == Safety.RECOMMENDED ||
            (e.safety == Safety.ADVANCED && e.category in setOf(Category.ADS, Category.THIRD_PARTY, Category.GAMING))
        AGGRESSIVE -> e.safety != Safety.UNSAFE && e.category != Category.INPUT
    }
}

data class ToolsState(
    val loading: Boolean = false,
    val roles: List<RoleInfo> = emptyList(),
    val keyboards: KeyboardInfo? = null,
    val tweaks: TweakState? = null,
)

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
    val tools: ToolsState = ToolsState(),
    val update: UpdateInfo? = null,
    val bloatListStatus: String? = null,
    val restorePlan: RestorePlan? = null,
    val message: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = AppRepository(app)
    val powerRepo = PowerRepository(repo.userId)
    val langRepo = LanguageRepository(app, repo.userId)
    val firewall = FirewallRepository(app)
    val permRepo = PermissionRepository(app, repo.userId, firewall)
    val toolsRepo = ToolsRepository(app, repo.userId)
    private val onlineList = OnlineBloatList(app)
    private val installer = ApkInstaller(app, repo.userId)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui
    val shizuku: StateFlow<ShizukuState> = ShizukuShell.state

    init {
        onlineList.loadCached()?.let { n -> _ui.update { it.copy(bloatListStatus = str(R.string.list_cached, n)) } }
        refreshBloatList(silent = true)
        checkUpdate(silent = true)
        viewModelScope.launch {
            ShizukuShell.state.collect {
                if (it == ShizukuState.READY) {
                    reload()
                    // Firewall rules are lost on reboot: put them back.
                    val failed = firewall.reapply()
                    if (failed > 0) {
                        _ui.update { s -> s.copy(message = str(R.string.firewall_reapply_failed, failed)) }
                    }
                }
            }
        }
    }

    // ---------------- Online list & updates ----------------

    fun refreshBloatList(silent: Boolean = false) = viewModelScope.launch {
        runCatching { onlineList.refresh() }
            .onSuccess { n ->
                _ui.update { it.copy(bloatListStatus = str(R.string.list_updated, n)) }
                if (_ui.value.apps.isNotEmpty()) reload()
            }
            .onFailure { t ->
                if (!silent) _ui.update { it.copy(message = str(R.string.list_download_failed, t.message ?: t.toString())) }
            }
    }

    fun checkUpdate(silent: Boolean = false) = viewModelScope.launch {
        runCatching { UpdateChecker.check(io.github.bortokox.xiaomiutilitytool.BuildConfig.VERSION_NAME) }
            .onSuccess { info ->
                _ui.update {
                    when {
                        info != null -> it.copy(update = info)
                        silent -> it
                        else -> it.copy(message = str(R.string.update_latest))
                    }
                }
            }
            .onFailure { t -> if (!silent) _ui.update { it.copy(message = str(R.string.update_failed, t.message ?: t.toString())) } }
    }

    fun dismissUpdate() = _ui.update { it.copy(update = null) }

    // ---------------- Presets ----------------

    fun applyPreset(p: Preset) = _ui.update { s ->
        val pick = s.apps.filter { a ->
            a.bloat != null && a.status == AppStatus.INSTALLED && !a.isProtected && p.matches(a.bloat)
        }
        val tiers = pick.mapNotNull { it.bloat?.safety }.toSet()
        s.copy(safetyFilter = s.safetyFilter + tiers, selected = pick.map { it.pkg }.toSet())
    }

    // ---------------- Tools ----------------

    fun loadTools() = viewModelScope.launch {
        if (ShizukuShell.state.value != ShizukuState.READY) return@launch
        _ui.update { it.copy(tools = it.tools.copy(loading = true)) }
        runCatching {
            ToolsState(false, toolsRepo.roles(), toolsRepo.keyboards(), toolsRepo.tweaks())
        }.onSuccess { t -> _ui.update { it.copy(tools = t) } }
            .onFailure { e -> _ui.update { it.copy(tools = it.tools.copy(loading = false), error = e.message ?: e.toString()) } }
    }

    /** Runs a tool action, shows its result and refreshes the Tools data. */
    private fun tool(block: suspend () -> ActionResult) = viewModelScope.launch {
        _ui.update { it.copy(running = true) }
        val r = block()
        _ui.update { it.copy(running = false, lastResults = listOf(r)) }
        loadTools()
    }

    fun setRole(role: String, pkg: String) = tool { toolsRepo.setRole(role, pkg) }
    fun setKeyboard(id: String) = tool { toolsRepo.setKeyboard(id) }
    fun setPrivateDns(host: String?) = tool { toolsRepo.setPrivateDns(host) }
    fun setAnimationScale(v: Float) = tool { toolsRepo.setAnimationScale(v) }
    fun setDensity(dpi: Int?) = tool { toolsRepo.setDensity(dpi) }
    fun setRefreshRate(hz: Int?) = tool { toolsRepo.setRefreshRate(hz) }

    fun openHidden(h: HiddenSetting) = viewModelScope.launch {
        val r = toolsRepo.open(h)
        if (!r.ok) _ui.update { it.copy(message = "${h.title}: ${r.message}") }
    }

    /** Re-installs / enables / unfreezes the core Google packages that exist on the ROM. */
    fun enableGoogle() = viewModelScope.launch {
        val apps = _ui.value.apps.associateBy { it.pkg }
        val results = ToolsRepository.GOOGLE_PACKAGES.map { (pkg, name) ->
            val item = apps[pkg]
            when {
                item == null -> ActionResult(pkg, str(R.string.enable_fmt, name), false, str(R.string.google_not_included))
                item.status == AppStatus.INSTALLED && !item.suspended -> ActionResult(pkg, str(R.string.enable_fmt, name), true, str(R.string.already_enabled))
                else -> repo.apply(item, Action.RESTORE)
            }
        }
        _ui.update { it.copy(lastResults = results) }
        reload()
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
        if (t == Tab.TOOLS) loadTools()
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
                _ui.update { it.copy(running = false, message = str(R.string.install_cant, t.message ?: t.toString())) }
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
            str(R.string.backup_saved, backup.removed.size, backup.disabled.size, backup.power.size, backup.languages.size)
        }.getOrElse { str(R.string.backup_failed, it.message ?: it.toString()) }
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
                if (plan.isEmpty) it.copy(running = false, message = if (plan.skipped > 0) str(R.string.restore_nothing_skipped, plan.skipped)
                    else str(R.string.restore_nothing))
                else it.copy(running = false, restorePlan = plan)
            }
        }.onFailure { t ->
            _ui.update { it.copy(running = false, message = str(R.string.restore_failed, t.message ?: t.toString())) }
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
                    Tab.REMOVED -> a.status != AppStatus.INSTALLED || a.suspended
                    Tab.TOOLS, Tab.TRANSLATE, Tab.GLOBAL -> false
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
