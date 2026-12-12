package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.AppItem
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
)

class GlobalViewModel(app: Application) : AndroidViewModel(app) {
    val repo = GlobalRepository(app, PowerRepository(android.os.Process.myUid() / 100_000))
    private val _state = MutableStateFlow(GlobalState())
    val state: StateFlow<GlobalState> = _state

    init {
        refreshLocale()
        viewModelScope.launch { _state.update { it.copy(network = repo.networkDefaults()) } }
    }

    fun refreshLocale() = _state.update { it.copy(systemLocales = repo.systemLocales(), hour = repo.hourFormat()) }

    fun setLanguage(base: String, firstDay: FirstDay, temp: TempUnit, hour: HourFormat) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        val r = repo.setSystemLanguage(repo.buildTag(base, firstDay, temp), hour)
        _state.update { it.copy(busy = false, results = listOf(r)) }
        refreshLocale()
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

    fun dismissResults() = _state.update { it.copy(results = null) }
}
