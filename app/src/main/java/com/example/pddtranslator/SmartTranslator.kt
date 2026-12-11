package com.example.pddtranslator

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import android.os.SystemClock
import java.util.LinkedHashMap

/**
 * ML Kit runs off the UI thread. Never queue old screens or repaint an old viewport.
 * No OCR, screenshots or network translation requests.
 */
class SmartTranslator(private val onChanged: () -> Unit) {
    private val client: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.CHINESE)
            .setTargetLanguage(TranslateLanguage.RUSSIAN)
            .build()
    )
    private val viewport = VisibleTranslationQueue(100)
    // Failed strings are retried after a while: a model that was not ready yet must not
    // blacklist a phrase for the rest of the session.
    private val failedAt = HashMap<String, Long>()
    private var lastAttempt = 0L
    private val translated = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean =
            size > 600
    }
    private var downloading = false
    private var ready = false
    private var working = false
    private var inflight: String? = null
    private var closed = false
    private var error: String? = null

    fun start() {
        if (closed || ready || downloading) return
        downloading = true
        error = null
        lastAttempt = SystemClock.uptimeMillis()
        client.downloadModelIfNeeded()
            .addOnSuccessListener {
                if (closed) return@addOnSuccessListener
                downloading = false
                ready = true
                drain()
            }
            .addOnFailureListener { e ->
                if (closed) return@addOnFailureListener
                downloading = false
                error = e.localizedMessage ?: "Не удалось загрузить языковую модель"
                onChanged()
            }
    }

    fun retry() {
        error = null
        failedAt.clear()
        start()
    }

    fun state(): String = when {
        closed -> "Остановлен"
        ready -> "Готов (китайский → русский). Переведено: " + translated.size +
            ", ошибок: " + failedAt.size + ", в очереди: " + viewport.size()
        downloading -> "Загрузка модели перевода… (требуется интернет)"
        error != null -> "Ошибка загрузки модели: " + error + ". Повторится сама, нужен интернет."
        else -> "Модель ещё не загружена"
    }

    /** Call once per settled screen scan; order is top-to-bottom reading order. */
    fun updateVisibleTexts(texts: Collection<String>) {
        if (closed) return
        viewport.replace(texts) { source ->
            Glossary.translate(source) != null ||
                translated.containsKey(source) || isFailed(source) ||
                source == inflight || !Glossary.hasCjk(source)
        }
        if (ready) {
            drain()
        } else if (!downloading && viewport.size() > 0 &&
            (error == null || SystemClock.uptimeMillis() - lastAttempt >= RETRY_DOWNLOAD_MS)
        ) {
            // No internet when the service started must not switch translation off for good.
            start()
        }
    }

    /** No pending work from previous tabs or off-screen scrolled content. */
    fun clearViewport() {
        viewport.clear()
        // An already running ML Kit Task cannot be cancelled; it may fill the
        // cache, but it cannot trigger a repaint unless this text is visible again.
    }

    /** Returns only existing translations, never starts work or changes viewport. */
    fun lookup(raw: String): String? {
        Glossary.translate(raw)?.let { return it }
        val source = raw.trim()
        if (closed || !Glossary.hasCjk(source)) return null
        return translated[source]
    }

    fun isFailed(source: String): Boolean {
        val at = failedAt[source.trim()] ?: return false
        return SystemClock.uptimeMillis() - at < RETRY_FAILED_MS
    }

    private fun markFailed(source: String) {
        failedAt[source] = SystemClock.uptimeMillis()
    }

    private companion object {
        const val RETRY_DOWNLOAD_MS = 20_000L
        const val RETRY_FAILED_MS = 60_000L
    }

    private fun drain() {
        if (closed || !ready || working) return
        val source = viewport.poll() ?: return
        working = true
        inflight = source
        client.translate(source)
            .addOnSuccessListener { result ->
                if (closed) return@addOnSuccessListener
                val text = result.trim()
                if (text.isNotEmpty() && text != source) translated[source] = text
                else markFailed(source)
                working = false
                inflight = null
                if (viewport.isVisible(source)) onChanged()
                drain()
            }
            .addOnFailureListener {
                if (closed) return@addOnFailureListener
                markFailed(source)
                working = false
                inflight = null
                if (viewport.isVisible(source)) onChanged()
                drain()
            }
    }

    fun close() {
        if (closed) return
        closed = true
        // Pinduoduo may expose addresses, names or order information in text
        // that passes through ML Kit. Release all in-process copies when the
        // user turns the service off; no new results are accepted after close.
        viewport.clear()
        translated.clear()
        failedAt.clear()
        inflight = null
        ready = false
        downloading = false
        working = false
        error = null
        client.close()
    }
}
