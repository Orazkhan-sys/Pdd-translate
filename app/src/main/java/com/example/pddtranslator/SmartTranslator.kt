package com.example.pddtranslator

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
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
    private val failed = HashSet<String>()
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
        failed.clear()
        start()
    }

    fun state(): String = when {
        closed -> "Остановлен"
        ready -> "Готов (китайский → русский, без OCR)"
        downloading -> "Загрузка модели перевода… (требуется интернет)"
        error != null -> "Ошибка загрузки модели: " + error
        else -> "Модель ещё не загружена"
    }

    /** Call once per settled screen scan; order is top-to-bottom reading order. */
    fun updateVisibleTexts(texts: Collection<String>) {
        if (closed) return
        viewport.replace(texts) { source ->
            Glossary.translate(source) != null ||
                translated.containsKey(source) || failed.contains(source) ||
                source == inflight || !Glossary.hasCjk(source)
        }
        if (ready) drain() else if (!downloading && error == null && viewport.size() > 0) start()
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

    fun isFailed(source: String): Boolean = source.trim() in failed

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
                else failed.add(source)
                working = false
                inflight = null
                if (viewport.isVisible(source)) onChanged()
                drain()
            }
            .addOnFailureListener {
                if (closed) return@addOnFailureListener
                failed.add(source)
                working = false
                inflight = null
                if (viewport.isVisible(source)) onChanged()
                drain()
            }
    }

    fun close() {
        closed = true
        viewport.clear()
        client.close()
    }
}
