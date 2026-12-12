package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.AdBlocker
import io.github.bortokox.xiaomiutilitytool.data.AdItem
import io.github.bortokox.xiaomiutilitytool.data.AppRepository
import io.github.bortokox.xiaomiutilitytool.data.DnsRepository
import io.github.bortokox.xiaomiutilitytool.data.DnsState
import io.github.bortokox.xiaomiutilitytool.data.FirewallRepository
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuState
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A DNS host whose test failed, waiting for "apply anyway". */
data class DnsConfirm(val host: String, val error: String)

data class PrivacyState(
    val dns: DnsState? = null,
    /** host -> handshake result; a key with a null value is being tested. */
    val latency: Map<String, Result<Long>?> = emptyMap(),
    val confirm: DnsConfirm? = null,
    val busy: Boolean = false,
    val progress: Pair<Int, Int>? = null,
    val results: List<ActionResult>? = null,
    /** Bumped after firewall changes so the ad list re-reads blocked apps. */
    val revision: Int = 0,
)

class PrivacyViewModel(app: Application) : AndroidViewModel(app) {
    private val firewall = FirewallRepository(app)
    val ads = AdBlocker(AppRepository(app), firewall)
    private val dnsRepo = DnsRepository()

    private val _state = MutableStateFlow(PrivacyState())
    val state: StateFlow<PrivacyState> = _state

    init {
        loadDns()
    }

    fun loadDns() = viewModelScope.launch {
        if (ShizukuShell.state.value != ShizukuState.READY) return@launch
        _state.update { it.copy(dns = dnsRepo.current()) }
    }

    fun testAll() = viewModelScope.launch {
        val hosts = DnsRepository.PRESETS.map { it.host } + listOfNotNull(_state.value.dns?.activeHost)
        _state.update { s -> s.copy(latency = s.latency + hosts.associateWith { null }) }
        hosts.distinct().map { h ->
            async { h to dnsRepo.test(h) }
        }.awaitAll().forEach { (h, r) -> _state.update { s -> s.copy(latency = s.latency + (h to r)) } }
    }

    /**
     * [host] null = off, "" = automatic. A hostname is tested first: if it can't be reached the
     * phone would lose DNS, so the user has to confirm ([force]).
     */
    fun setDns(host: String?, force: Boolean = false) = viewModelScope.launch {
        _state.update { it.copy(busy = true, confirm = null) }
        if (!host.isNullOrEmpty() && !force) {
            _state.update { s -> s.copy(latency = s.latency + (host to null)) }
            val t = dnsRepo.test(host)
            _state.update { s -> s.copy(latency = s.latency + (host to t)) }
            t.exceptionOrNull()?.let { e ->
                _state.update { it.copy(busy = false, confirm = DnsConfirm(host, e.message ?: e.javaClass.simpleName)) }
                return@launch
            }
        }
        val r = dnsRepo.set(host)
        _state.update { it.copy(busy = false, results = listOf(r), dns = dnsRepo.current()) }
    }

    fun dismissConfirm() = _state.update { it.copy(confirm = null) }

    /** [kill] switches the selected ad sources off (true) or back on; [adDns] also sets AdGuard DNS. */
    fun applyAds(items: List<AdItem>, kill: Boolean, adDns: Boolean, onDone: () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = true, progress = 0 to 1) }
        val results = ads.apply(items, kill) { d, t -> _state.update { it.copy(progress = d to t) } }.toMutableList()
        if (kill && adDns) {
            val host = DnsRepository.AD_BLOCKING_DEFAULT
            val t = dnsRepo.test(host)
            results += t.fold(
                onSuccess = { dnsRepo.set(host) },
                onFailure = { e ->
                    ActionResult("dns", host, false, e.message ?: e.javaClass.simpleName)
                },
            )
        }
        _state.update {
            it.copy(busy = false, progress = null, results = results, revision = it.revision + 1)
        }
        loadDns()
        onDone()
    }

    fun dismissResults() = _state.update { it.copy(results = null) }
}
