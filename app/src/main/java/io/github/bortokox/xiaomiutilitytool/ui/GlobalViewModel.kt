package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.AppRepository
import io.github.bortokox.xiaomiutilitytool.data.CheckId
import io.github.bortokox.xiaomiutilitytool.data.CheckItem
import io.github.bortokox.xiaomiutilitytool.data.CheckState
import io.github.bortokox.xiaomiutilitytool.data.FixKind
import io.github.bortokox.xiaomiutilitytool.data.GoogleChecklist
import io.github.bortokox.xiaomiutilitytool.data.FirstDay
import io.github.bortokox.xiaomiutilitytool.data.GlobalRepository
import io.github.bortokox.xiaomiutilitytool.data.HourFormat
import io.github.bortokox.xiaomiutilitytool.data.NetworkDefaults
import io.github.bortokox.xiaomiutilitytool.data.PowerRepository
import io.github.bortokox.xiaomiutilitytool.data.TempUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GlobalState(
    val systemLocales: String = "",
    val hour: HourFormat = HourFormat.AUTO,
    val notifStatus: Map<String, Boolean> = emptyMap(),
    val notifLoading: Boolean = false,
    val network: NetworkDefaults? = null,
    val busy: Boolean = false,
    val progress: Pair<Int, Int>? = null,
    val results: List<ActionResult>? = null,
    val checks: List<CheckItem>? = null,
    val checksLoading: Boolean = false,
    val romRegion: String? = null,
)

class GlobalViewModel(app: Application) : AndroidViewModel(app) {
    private val power = PowerRepository(android.os.Process.myUid() / 100_000)
    val repo = GlobalRepository(app, power)
    private val checklist = GoogleChecklist(app, AppRepository(app), power, repo)
    private val _state = MutableStateFlow(GlobalState())
    val state: StateFlow<GlobalState> = _state

    init {
        refreshLocale()
        viewModelScope.launch { _state.update { it.copy(network = repo.networkDefaults()) } }
        viewModelScope.launch { _state.update { it.copy(romRegion = runCatching { repo.romRegion() }.getOrNull()) } }
    }

    fun refreshLocale() = _state.update { it.copy(systemLocales = repo.systemLocales(), hour = repo.hourFormat()) }

    fun setLanguage(base: String, firstDay: FirstDay, temp: TempUnit, hour: HourFormat) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        val r = repo.setSystemLanguage(repo.buildTag(base, firstDay, temp), hour)
        _state.update { it.copy(busy = false, results = listOf(r)) }
        refreshLocale()
    }

    fun setRegion(cc: String, onDone: () -> Unit = {}) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        val r = repo.setRegion(cc)
        _state.update { it.copy(busy = false, results = listOf(r)) }
        refreshLocale()
        onDone()
    }

    fun openRegionSettings(onFail: () -> Unit) = viewModelScope.launch {
        if (!repo.openRegionSettings()) onFail()
    }

    fun loadNotifications(apps: List<AppItem>) = viewModelScope.launch {
        if (apps.isEmpty()) return@launch
        _state.update { it.copy(notifLoading = true) }
        val s = runCatching { repo.notificationStatus(apps) }.getOrDefault(emptyMap())
        _state.update { it.copy(notifLoading = false, notifStatus = s) }
    }

    fun fixNotifications(apps: List<AppItem>, enable: Boolean) = viewModelScope.launch {
        _state.update { it.copy(busy = true, progress = 0 to apps.size) }
        val r = repo.fixNotifications(apps, enable) { d, t -> _state.update { it.copy(progress = d to t) } }
        _state.update { it.copy(busy = false, progress = null, results = r) }
        loadNotifications(apps)
    }

    fun setNetwork(enable: Boolean) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        val r = repo.setGlobalNetwork(enable)
        _state.update { it.copy(busy = false, results = listOf(r), network = repo.networkDefaults()) }
    }

    fun runChecks(apps: List<AppItem>) = viewModelScope.launch {
        if (apps.isEmpty() || _state.value.checksLoading) return@launch
        _state.update { it.copy(checksLoading = true) }
        val c = runCatching { checklist.run(apps) }.getOrNull()
        _state.update { it.copy(checksLoading = false, checks = c ?: it.checks) }
    }

    /** Fixes [ids] (all fixable automatic checks when null), then [onDone] reloads the app list. */
    fun fixChecks(apps: List<AppItem>, ids: List<CheckId>?, onDone: () -> Unit) = viewModelScope.launch {
        val todo = ids ?: _state.value.checks.orEmpty()
            .filter { it.fixable && it.state != CheckState.OK && it.id.fix == FixKind.AUTO }.map { it.id }
        if (todo.isEmpty()) return@launch
        _state.update { it.copy(busy = true, progress = 0 to todo.size) }
        val results = ArrayList<ActionResult>()
        todo.forEachIndexed { i, id ->
            results += checklist.fix(id, apps)
            _state.update { it.copy(progress = (i + 1) to todo.size) }
        }
        _state.update { it.copy(busy = false, progress = null, results = results, network = repo.networkDefaults()) }
        onDone()
    }

    fun dismissResults() = _state.update { it.copy(results = null) }
}
