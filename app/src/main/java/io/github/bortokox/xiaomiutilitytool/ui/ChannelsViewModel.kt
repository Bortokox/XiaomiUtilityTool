package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.data.AppChannels
import io.github.bortokox.xiaomiutilitytool.data.AppItem
import io.github.bortokox.xiaomiutilitytool.data.AppStatus
import io.github.bortokox.xiaomiutilitytool.data.Channel
import io.github.bortokox.xiaomiutilitytool.data.ChannelRepository
import io.github.bortokox.xiaomiutilitytool.translate.Cjk
import io.github.bortokox.xiaomiutilitytool.translate.Phrasebook
import io.github.bortokox.xiaomiutilitytool.translate.TranslationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChannelsState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val apps: List<AppChannels> = emptyList(),
    /** Chinese channel name or description -> translation. */
    val translations: Map<String, String> = emptyMap(),
    val chineseOnly: Boolean = true,
    val promoOnly: Boolean = false,
    val query: String = "",
    val busy: Boolean = false,
    val results: List<ActionResult>? = null,
)

class ChannelsViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ChannelRepository(app)
    private val _state = MutableStateFlow(ChannelsState())
    val state: StateFlow<ChannelsState> = _state

    fun load(apps: List<AppItem>, force: Boolean = false) = viewModelScope.launch {
        val s = _state.value
        if (s.loading || (s.loaded && !force)) return@launch
        val installed = apps.filter { it.status == AppStatus.INSTALLED }
        if (installed.isEmpty()) return@launch
        _state.update { it.copy(loading = true, error = null) }
        runCatching { repo.load(installed) }
            .onSuccess { list ->
                _state.update { it.copy(loading = false, loaded = true, apps = list) }
                translate(list)
            }
            .onFailure { t -> _state.update { it.copy(loading = false, loaded = true, error = t.message ?: t.toString()) } }
    }

    /** Phrasebook always; machine translation only if the offline model is already downloaded. */
    private suspend fun translate(list: List<AppChannels>) {
        val texts = list.flatMap { a -> a.channels.flatMap { listOf(it.name, it.desc) } }.filter { Cjk.has(it) }.distinct()
        if (texts.isEmpty()) return
        val target = TranslationEngine.target.value
        val quick = texts.associateWith { t -> Cjk.translate(t) { p -> Phrasebook.lookup(p, target) } }
            .filterValues { it != null && !Cjk.has(it) }.mapValues { it.value!! }
        _state.update { it.copy(translations = quick) }
        if (!runCatching { TranslationEngine.modelReady() }.getOrDefault(false)) return
        val rest = texts.filter { it !in quick }
        val done = runCatching { TranslationEngine.translateTexts(rest) }.getOrNull() ?: return
        val more = rest.zip(done).mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
        _state.update { it.copy(translations = it.translations + more) }
    }

    fun setChineseOnly(v: Boolean) = _state.update { it.copy(chineseOnly = v) }
    fun setPromoOnly(v: Boolean) = _state.update { it.copy(promoOnly = v) }
    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun visible(s: ChannelsState): List<AppChannels> {
        val q = s.query.trim().lowercase()
        return s.apps.mapNotNull { a ->
            val chs = a.channels.filter { c -> (!s.promoOnly || c.promotional) }
            if (chs.isEmpty()) return@mapNotNull null
            if (s.chineseOnly && a.channels.none { it.chinese }) return@mapNotNull null
            if (q.isNotEmpty() && !a.app.label.lowercase().contains(q) && !a.app.pkg.contains(q) &&
                chs.none { c -> c.name.lowercase().contains(q) || s.translations[c.name]?.lowercase()?.contains(q) == true }
            ) return@mapNotNull null
            a.copy(channels = chs)
        }
    }

    /** Promotional channels that are still on, across all apps. */
    fun promoOn(s: ChannelsState): List<Pair<AppItem, Channel>> =
        s.apps.flatMap { a -> a.channels.filter { it.promotional && !it.muted }.map { a.app to it } }

    fun setMuted(items: List<Pair<AppItem, Channel>>, mute: Boolean) = viewModelScope.launch {
        if (items.isEmpty()) return@launch
        _state.update { it.copy(busy = true) }
        val r = repo.setMuted(items, mute)
        // Reflect successful changes without reloading every app.
        val changed = items.zip(r).filter { it.second.ok }.map { (ac, _) -> ac.first.pkg to ac.second.id }.toSet()
        val reloaded = runCatching { repo.load(items.map { it.first }.distinctBy { it.pkg }) }.getOrNull()
        _state.update { s ->
            val apps = if (reloaded != null) {
                val m = reloaded.associateBy { it.app.pkg }
                s.apps.map { m[it.app.pkg] ?: it }
            } else s.apps.map { a ->
                a.copy(channels = a.channels.map { c ->
                    if (a.app.pkg to c.id in changed) c.copy(importance = if (mute) 0 else 3) else c
                })
            }
            s.copy(busy = false, apps = apps, results = if (items.size == 1 && r.all { it.ok }) null else r)
        }
    }

    fun open(pkg: String, id: String) = viewModelScope.launch { repo.openSettings(pkg, id) }

    fun dismissResults() = _state.update { it.copy(results = null) }
}
