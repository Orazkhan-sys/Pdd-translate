package com.example.pddtranslator

import android.os.SystemClock
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.LinkedHashMap

/**
 * Two independent on-device ML Kit lanes: Chinese→Russian and English→Russian.
 * Each lane has its own visible queue and download state, so an English model
 * download never stalls an already-working Chinese translation.
 * No OCR or remote text-translation API is used.
 */
class SmartTranslator(private val onChanged: () -> Unit) {
    private class Lane(sourceLanguage: String) {
        val client: Translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(sourceLanguage)
                .setTargetLanguage(TranslateLanguage.RUSSIAN)
                .build()
        )
        val viewport = VisibleTranslationQueue(100)
        var ready = false
        var downloading = false
        var working = false
        var inflight: String? = null
        var lastAttempt = 0L
        var error: String? = null
    }

    private val chinese = Lane(TranslateLanguage.CHINESE)
    private val english = Lane(TranslateLanguage.ENGLISH)

    // Source phrases may contain order details; this LRU is strictly in-memory.
    private val translated = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean =
            size > 600
    }
    private val failedAt = HashMap<String, Long>()
    private var closed = false

    private companion object {
        const val RETRY_DOWNLOAD_MS = 20_000L
        const val RETRY_FAILED_MS = 60_000L
    }

    fun start() {
        // Keep existing behaviour: prepare Chinese as soon as service starts.
        startLane(chinese)
    }

    private fun startLane(lane: Lane) {
        if (closed || lane.ready || lane.downloading) return
        lane.downloading = true
        lane.error = null
        lane.lastAttempt = SystemClock.uptimeMillis()
        lane.client.downloadModelIfNeeded()
            .addOnSuccessListener {
                if (closed) return@addOnSuccessListener
                lane.downloading = false
                lane.ready = true
                drain(lane)
                onChanged()
            }
            .addOnFailureListener { e ->
                if (closed) return@addOnFailureListener
                lane.downloading = false
                lane.error = e.localizedMessage ?: "Не удалось загрузить языковую модель"
                onChanged()
            }
    }

    fun retry() {
        if (closed) return
        failedAt.clear()
        chinese.error = null
        english.error = null
        startLane(chinese)
        if (english.viewport.size() > 0) startLane(english)
    }

    private fun laneStatus(name: String, lane: Lane): String = when {
        closed -> name + ": остановлен"
        lane.ready -> name + ": готов"
        lane.downloading -> name + ": загрузка модели…"
        lane.error != null -> name + ": ошибка загрузки (нужен интернет)"
        else -> name + ": при первом использовании"
    }

    fun state(): String =
        laneStatus("Китайский", chinese) + " · " + laneStatus("Английский", english) +
            ". Переведено: " + translated.size +
            ", ошибок: " + failedAt.size +
            ", в очереди: " + (chinese.viewport.size() + english.viewport.size())

    /** Replaces both queues atomically from a single accepted viewport scan. */
    fun updateVisibleTexts(texts: Collection<String>) {
        if (closed) return
        val zh = ArrayList<String>()
        val en = ArrayList<String>()
        for (raw in texts) {
            when (TranslationRouter.source(raw)) {
                TranslationRouter.Source.CHINESE -> zh.add(raw)
                TranslationRouter.Source.ENGLISH -> en.add(raw)
                TranslationRouter.Source.NONE -> Unit
            }
        }
        chinese.viewport.replace(zh) { shouldSkip(it, chinese) }
        english.viewport.replace(en) { shouldSkip(it, english) }

        for (lane in listOf(chinese, english)) {
            if (lane.ready) {
                drain(lane)
            } else if (!lane.downloading && lane.viewport.size() > 0 &&
                (lane.error == null ||
                    SystemClock.uptimeMillis() - lane.lastAttempt >= RETRY_DOWNLOAD_MS)
            ) {
                // Load English lazily on the first actual English phrase.
                startLane(lane)
            }
        }
    }

    private fun shouldSkip(source: String, lane: Lane): Boolean =
        Glossary.translate(source) != null ||
            EnglishGlossary.translate(source) != null ||
            translated.containsKey(source) || isFailed(source) ||
            source == lane.inflight

    /** Drop pending work from all previous tabs, screens and scroll positions. */
    fun clearViewport() {
        chinese.viewport.clear()
        english.viewport.clear()
    }

    /** Return cached/local dictionary text only; never launch a translation here. */
    fun lookup(raw: String): String? {
        if (closed) return null
        Glossary.translate(raw)?.let { return it }
        EnglishGlossary.translate(raw)?.let { return it }
        val source = raw.trim()
        if (!TranslationRouter.isTranslatable(source)) return null
        return translated[source]
    }

    fun isFailed(source: String): Boolean {
        val at = failedAt[source.trim()] ?: return false
        return SystemClock.uptimeMillis() - at < RETRY_FAILED_MS
    }

    private fun markFailed(source: String) {
        failedAt[source] = SystemClock.uptimeMillis()
    }

    private fun drain(lane: Lane) {
        if (closed || !lane.ready || lane.working) return
        val source = lane.viewport.poll() ?: return
        lane.working = true
        lane.inflight = source
        lane.client.translate(source)
            .addOnSuccessListener { result ->
                if (closed) return@addOnSuccessListener
                val resultText = result.trim()
                if (resultText.isNotEmpty() && resultText != source) {
                    translated[source] = resultText
                } else {
                    markFailed(source)
                }
                lane.working = false
                lane.inflight = null
                if (lane.viewport.isVisible(source)) onChanged()
                drain(lane)
            }
            .addOnFailureListener {
                if (closed) return@addOnFailureListener
                markFailed(source)
                lane.working = false
                lane.inflight = null
                if (lane.viewport.isVisible(source)) onChanged()
                drain(lane)
            }
    }

    fun close() {
        if (closed) return
        closed = true
        clearViewport()
        translated.clear()
        failedAt.clear()
        for (lane in listOf(chinese, english)) {
            lane.inflight = null
            lane.ready = false
            lane.downloading = false
            lane.working = false
            lane.error = null
            lane.client.close()
        }
    }
}
