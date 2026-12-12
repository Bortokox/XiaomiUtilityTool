package io.github.bortokox.xiaomiutilitytool.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bortokox.xiaomiutilitytool.R
import io.github.bortokox.xiaomiutilitytool.data.ActionResult
import io.github.bortokox.xiaomiutilitytool.shell.ShizukuShell
import io.github.bortokox.xiaomiutilitytool.translate.ApkSource
import io.github.bortokox.xiaomiutilitytool.translate.ApkTextRewriter
import io.github.bortokox.xiaomiutilitytool.translate.ApkTranslateRepository
import io.github.bortokox.xiaomiutilitytool.translate.NotificationTranslatorService
import io.github.bortokox.xiaomiutilitytool.translate.Phrasebook
import io.github.bortokox.xiaomiutilitytool.translate.ScreenTranslatorService
import io.github.bortokox.xiaomiutilitytool.translate.TranslatedApk
import io.github.bortokox.xiaomiutilitytool.translate.TranslationEngine
import io.github.bortokox.xiaomiutilitytool.util.str
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TranslateState(
    /** null = checking */
    val modelReady: Boolean? = null,
    val modelBusy: Boolean = false,
    val bubble: Boolean = true,
    val notifHideOriginal: Boolean = false,
    val phrases: Int = 0,
    val source: ApkSource? = null,
    val analysis: ApkTextRewriter.Analysis? = null,
    val busy: Boolean = false,
    val progress: Pair<Int, Int>? = null,
    val result: TranslatedApk? = null,
    val originals: List<Pair<String, String>> = emptyList(),
    val message: String? = null,
    val lastResult: ActionResult? = null,
)

class TranslateViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ApkTranslateRepository(app, android.os.Process.myUid() / 100000)
    private val _state = MutableStateFlow(
        TranslateState(bubble = ScreenTranslatorService.bubbleEnabled(app), notifHideOriginal = NotificationTranslatorService.hideOriginal(app))
    )
    val state: StateFlow<TranslateState> = _state
    val target = TranslationEngine.target
    val serviceRunning = ScreenTranslatorService.running
    val notifConnected = NotificationTranslatorService.connected

    private val component = ComponentName(app, ScreenTranslatorService::class.java).flattenToString()
    private val notifComponent = ComponentName(app, NotificationTranslatorService::class.java).flattenToString()

    init {
        refresh()
        viewModelScope.launch {
            _state.update { it.copy(phrases = runCatching { Phrasebook.size }.getOrDefault(0)) }
            runCatching { Phrasebook.refresh() }.onSuccess { n -> _state.update { it.copy(phrases = n) } }
        }
    }

    fun refresh() = viewModelScope.launch {
        val ready = runCatching { TranslationEngine.modelReady() }.getOrDefault(false)
        _state.update { it.copy(modelReady = ready, originals = runCatching { repo.originals() }.getOrDefault(emptyList())) }
    }

    fun setTarget(tag: String) {
        TranslationEngine.setTarget(tag)
        _state.update { it.copy(modelReady = null, result = null) }
        refresh()
    }

    fun downloadModel() = viewModelScope.launch {
        _state.update { it.copy(modelBusy = true) }
        val r = runCatching { TranslationEngine.download() }
        _state.update {
            it.copy(
                modelBusy = false, modelReady = r.isSuccess,
                message = r.exceptionOrNull()?.let { e -> str(R.string.tr_model_failed, e.message ?: e.toString()) },
            )
        }
    }

    fun deleteModels() = viewModelScope.launch {
        _state.update { it.copy(modelBusy = true) }
        runCatching { TranslationEngine.deleteModels() }
        _state.update { it.copy(modelBusy = false, modelReady = false) }
    }

    // ---------------------------------------------------------------- on-screen translator

    /** Turns the accessibility service on/off with Shizuku (WRITE_SECURE_SETTINGS). */
    fun setService(on: Boolean) = viewModelScope.launch {
        if (ShizukuShell.state.value != io.github.bortokox.xiaomiutilitytool.shell.ShizukuState.READY) {
            openAccessibilitySettings(); return@launch
        }
        val cur = ShizukuShell.exec("settings get secure enabled_accessibility_services").output.trim()
        val list = cur.split(':').map { it.trim() }.filter { it.isNotEmpty() && it != "null" && it != component }
        val next = if (on) list + component else list
        val value = next.joinToString(":")
        val cmd = if (value.isEmpty()) "settings delete secure enabled_accessibility_services"
        else "settings put secure enabled_accessibility_services '$value'"
        val r = ShizukuShell.exec(cmd + if (on) " && settings put secure accessibility_enabled 1" else "")
        if (!r.ok) {
            _state.update { it.copy(message = str(R.string.tr_service_failed, r.output)) }
            openAccessibilitySettings()
        }
    }

    fun openAccessibilitySettings() {
        val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(i) }
    }

    fun setBubble(on: Boolean) {
        ScreenTranslatorService.setBubbleEnabled(getApplication(), on)
        _state.update { it.copy(bubble = on) }
    }

    // ---------------------------------------------------------------- notification translator

    /** Grants notification access (and our own notification permission) with Shizuku. */
    fun setNotificationTranslator(on: Boolean) = viewModelScope.launch {
        if (ShizukuShell.state.value != io.github.bortokox.xiaomiutilitytool.shell.ShizukuState.READY) {
            openNotificationAccessSettings(); return@launch
        }
        val pkg = getApplication<Application>().packageName
        val cmd = if (on) {
            (if (android.os.Build.VERSION.SDK_INT >= 33) "pm grant $pkg android.permission.POST_NOTIFICATIONS; " else "") +
                "cmd notification allow_listener $notifComponent"
        } else "cmd notification disallow_listener $notifComponent"
        val r = ShizukuShell.exec(cmd)
        if (!r.ok) {
            _state.update { it.copy(message = str(R.string.tr_service_failed, r.output)) }
            openNotificationAccessSettings()
        }
    }

    fun openNotificationAccessSettings() {
        val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(i) }
    }

    fun setHideOriginal(on: Boolean) {
        NotificationTranslatorService.setHideOriginal(getApplication(), on)
        _state.update { it.copy(notifHideOriginal = on) }
    }

    fun refreshPhrasebook() = viewModelScope.launch {
        val r = runCatching { Phrasebook.refresh(force = true) }
        _state.update {
            it.copy(
                phrases = r.getOrDefault(it.phrases),
                message = r.exceptionOrNull()?.let { e -> str(R.string.list_download_failed, e.message ?: e.toString()) }
                    ?: str(R.string.tr_phrasebook_updated, r.getOrDefault(0)),
            )
        }
    }

    // ---------------------------------------------------------------- APK translator

    private fun select(load: suspend () -> ApkSource) = viewModelScope.launch {
        _state.update { it.copy(busy = true, source = null, analysis = null, result = null, progress = null) }
        runCatching {
            val src = load()
            _state.update { it.copy(source = src) }
            repo.analyze(src)
        }.onSuccess { a -> _state.update { it.copy(busy = false, analysis = a) } }
            .onFailure { e -> _state.update { it.copy(busy = false, source = null, message = e.message ?: e.toString()) } }
    }

    fun pickInstalled(pkg: String) = select { repo.fromInstalled(pkg) }
    fun pickFiles(uris: List<Uri>) = select { repo.fromFiles(uris) }

    fun clearSource() = _state.update { it.copy(source = null, analysis = null, result = null, progress = null) }

    fun translate() = viewModelScope.launch {
        val src = _state.value.source ?: return@launch
        _state.update { it.copy(busy = true, progress = 0 to 1, result = null) }
        runCatching { repo.translate(src) { done, total -> _state.update { it.copy(progress = done to total) } } }
            .onSuccess { r -> _state.update { it.copy(busy = false, progress = null, result = r, originals = repo.originals()) } }
            .onFailure { e -> _state.update { it.copy(busy = false, progress = null, message = str(R.string.tr_apk_failed, e.message ?: e.toString())) } }
    }

    fun install(onDone: () -> Unit) = viewModelScope.launch {
        val r = _state.value.result ?: return@launch
        _state.update { it.copy(busy = true) }
        val res = runCatching { repo.install(r) }.getOrElse { ActionResult(r.source.pkg, "", false, it.message ?: it.toString()) }
        _state.update { it.copy(busy = false, lastResult = res, originals = repo.originals()) }
        onDone()
    }

    fun restore(pkg: String, onDone: () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        val res = runCatching { repo.restoreOriginal(pkg) }.getOrElse { ActionResult(pkg, "", false, it.message ?: it.toString()) }
        _state.update { it.copy(busy = false, lastResult = res, originals = repo.originals()) }
        onDone()
    }

    fun forget(pkg: String) {
        repo.forgetOriginal(pkg)
        _state.update { it.copy(originals = repo.originals()) }
    }

    fun exportName(): String = _state.value.result?.let { repo.exportName(it) } ?: "translated.apk"

    fun export(uri: Uri) = viewModelScope.launch {
        val r = _state.value.result ?: return@launch
        val res = runCatching { repo.export(r, uri) }
        _state.update { it.copy(message = res.exceptionOrNull()?.let { e -> e.message ?: e.toString() } ?: str(R.string.tr_saved)) }
    }

    fun dismissMessage() = _state.update { it.copy(message = null, lastResult = null) }
}
