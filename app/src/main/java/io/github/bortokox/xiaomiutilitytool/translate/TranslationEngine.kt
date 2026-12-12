package io.github.bortokox.xiaomiutilitytool.translate

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import io.github.bortokox.xiaomiutilitytool.App
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Chinese -> chosen language, on the device with Google ML Kit. The language models (~30 MB
 * each) are downloaded once; after that translation works offline.
 */
object TranslationEngine {
    private val prefs get() = App.instance.getSharedPreferences("translate", Context.MODE_PRIVATE)

    /** Languages ML Kit can translate Chinese into. */
    val targets: List<String> by lazy {
        TranslateLanguage.getAllLanguages().filter { it != TranslateLanguage.CHINESE }
            .sortedBy { displayName(it).lowercase() }
    }

    fun displayName(tag: String): String =
        Locale.forLanguageTag(tag).let { l -> l.getDisplayName(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) } }

    private val _target = MutableStateFlow(
        prefs.getString("target", null)?.takeIf { it in TranslateLanguage.getAllLanguages() }
            ?: Locale.getDefault().language.let { TranslateLanguage.fromLanguageTag(it) }
                ?.takeIf { it != TranslateLanguage.CHINESE } ?: TranslateLanguage.ENGLISH
    )
    val target: StateFlow<String> = _target

    fun setTarget(tag: String) {
        if (tag == _target.value) return
        prefs.edit().putString("target", tag).apply()
        _target.value = tag
        cache.clear()
    }

    private val lock = Mutex()
    private var translator: Translator? = null
    private var translatorTarget: String? = null

    private fun translator(): Translator {
        val t = _target.value
        translator?.takeIf { translatorTarget == t }?.let { return it }
        translator?.close()
        return Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.CHINESE).setTargetLanguage(t).build()
        ).also { translator = it; translatorTarget = t }
    }

    /** Whether both the Chinese and the target model are on the phone. */
    suspend fun modelReady(): Boolean {
        val have = RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }.toSet()
        // English is built in and never listed as downloaded.
        return listOf(TranslateLanguage.CHINESE, _target.value).all { it == TranslateLanguage.ENGLISH || it in have }
    }

    /** Downloads the models if needed (any network). */
    suspend fun download() = lock.withLock {
        translator().downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
    }

    /** Removes all downloaded language models. */
    suspend fun deleteModels() = lock.withLock {
        translator?.close(); translator = null
        val mm = RemoteModelManager.getInstance()
        mm.getDownloadedModels(TranslateRemoteModel::class.java).await().forEach { mm.deleteDownloadedModel(it).await() }
    }

    private val cache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 3000
    }

    /**
     * Translates free-text pieces (see [Cjk.pieces]); returns piece -> translation for the ones
     * that worked. Downloads the models first if needed.
     */
    suspend fun translatePieces(pieces: Collection<String>, onProgress: (Int, Int) -> Unit = { _, _ -> }): Map<String, String> {
        download()
        return lock.withLock {
            val tr = translator()
            val out = HashMap<String, String>()
            val list = pieces.distinct()
            val target = _target.value
            list.forEachIndexed { i, p ->
                val hit = Phrasebook.lookup(p, target) ?: synchronized(cache) { cache[p] }
                val t = hit ?: runCatching { tr.translate(p).await() }.getOrNull()?.also { r -> synchronized(cache) { cache[p] = r } }
                if (!t.isNullOrBlank()) out[p] = t
                if (i % 10 == 0 || i == list.size - 1) onProgress(i + 1, list.size)
            }
            out
        }
    }

    /** Translates whole UI texts, keeping format specifiers and line breaks. null = unchanged. */
    suspend fun translateTexts(texts: List<String>): List<String?> {
        val map = translatePieces(texts.flatMap { Cjk.pieces(it) })
        return texts.map { s -> Cjk.translate(s) { map[it] } }
    }
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
    addOnCanceledListener { c.cancel() }
}
