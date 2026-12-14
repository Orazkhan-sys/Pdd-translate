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
 * Accessibility and verified OCR phrases share one memory-only translation cache.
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
    private val translated = TranslationMemory()
    private var visibleCaptionInputs: Set<String> = emptySet()
    private val failedAt = HashMap<String, Long>()
    private var visibleChinese: Set<String> = emptySet()
    private var visibleEnglish: Set<String> = emptySet()
    // Original Chinese phrase -> English-only result to be translated a second
    // time. This map stays in memory and is wiped on viewport invalidation.
    private val englishFallback = LinkedHashMap<String, String>()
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
    fun updateVisibleTexts(texts: Collection<String>, captionInputs: Set<String> = emptySet()) {
        if (closed) return
        visibleCaptionInputs = captionInputs
        val zh = LinkedHashSet<String>()
        val en = LinkedHashSet<String>()
        for (raw in texts) {
            when (TranslationRouter.source(raw)) {
                TranslationRouter.Source.CHINESE -> zh.add(raw)
                TranslationRouter.Source.ENGLISH -> en.add(raw)
                TranslationRouter.Source.NONE -> Unit
            }
        }
        visibleChinese = zh
        visibleEnglish = en
        // Preserve pending fallbacks only while their original labels are visible.
        englishFallback.keys.retainAll(visibleChinese)
        chinese.viewport.replace(zh) { shouldSkip(it, chinese) }
        refreshEnglishQueue()
        ensureLane(chinese)
        ensureLane(english)
    }

    private fun ensureLane(lane: Lane) {
        if (lane.ready) {
            drain(lane)
        } else if (!lane.downloading && lane.viewport.size() > 0 &&
            (lane.error == null ||
                SystemClock.uptimeMillis() - lane.lastAttempt >= RETRY_DOWNLOAD_MS)
        ) {
            startLane(lane)
        }
    }

    private fun refreshEnglishQueue() {
        val wanted = LinkedHashSet<String>(visibleEnglish)
        val finished = ArrayList<String>()
        for ((chineseRaw, englishText) in englishFallback) {
            if (chineseRaw !in visibleChinese) continue
            // Some short English outputs have an exact safe Russian glossary.
            val ready = EnglishGlossary.translate(englishText) ?: translated[englishText]
            if (ready != null) {
                remember(chineseRaw, ready)
                finished.add(chineseRaw)
            } else wanted.add(englishText)
        }
        for (source in finished) englishFallback.remove(source)
        english.viewport.replace(wanted) { shouldSkip(it, english) }
        ensureLane(english)
    }

    private fun shouldSkip(source: String, lane: Lane): Boolean =
        Glossary.translate(source) != null ||
            EnglishGlossary.translate(source) != null ||
            translated.containsKey(source) || isFailed(source) ||
            (lane === chinese && englishFallback.containsKey(source)) ||
            source == lane.inflight

    /** Drop pending work from all previous tabs, screens and scroll positions. */
    fun clearViewport() {
        chinese.viewport.clear()
        english.viewport.clear()
        visibleChinese = emptySet()
        visibleEnglish = emptySet()
        visibleCaptionInputs = emptySet()
        englishFallback.clear()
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

    private fun remember(source: String, result: String, caption: Boolean = false) {
        if (!translated.remember(source, result, caption || source in visibleCaptionInputs)) {
            markFailed(source)
        }
    }

    private fun drain(lane: Lane) {
        if (closed || !lane.ready || lane.working) return
        val source = lane.viewport.poll() ?: return
        lane.working = true
        lane.inflight = source
        val caption = source in visibleCaptionInputs
        lane.client.translate(source)
            .addOnSuccessListener { result ->
                if (closed) return@addOnSuccessListener
                val resultText = result.trim()
                val decision = TranslationOutputGuard.decide(source, resultText)
                var notifyOriginal = false
                if (lane === chinese && decision == TranslationOutputGuard.Decision.RETRY_FROM_ENGLISH) {
                    // Some on-device Chinese outputs are English despite the
                    // explicitly configured Russian target. Do not display them.
                    englishFallback[source] = resultText
                    if (chinese.viewport.isVisible(source)) refreshEnglishQueue()
                    notifyOriginal = chinese.viewport.isVisible(source)
                } else if (decision == TranslationOutputGuard.Decision.ACCEPT) {
                    remember(source, resultText, caption)
                    if (lane === english) {
                        val matches = englishFallback.filterValues { it == source }.keys.toList()
                        for (original in matches) {
                            remember(original, resultText)
                            notifyOriginal = notifyOriginal || original in visibleChinese
                            englishFallback.remove(original)
                        }
                    }
                } else {
                    markFailed(source)
                    if (lane === english) {
                        val matches = englishFallback.filterValues { it == source }.keys.toList()
                        for (original in matches) {
                            markFailed(original)
                            notifyOriginal = notifyOriginal || original in visibleChinese
                            englishFallback.remove(original)
                        }
                    }
                }
                lane.working = false
                lane.inflight = null
                if (lane.viewport.isVisible(source) || notifyOriginal) onChanged()
                drain(lane)
            }
            .addOnFailureListener {
                if (closed) return@addOnFailureListener
                markFailed(source)
                var notifyOriginal = false
                if (lane === english) {
                    val matches = englishFallback.filterValues { it == source }.keys.toList()
                    for (original in matches) {
                        markFailed(original)
                        notifyOriginal = notifyOriginal || original in visibleChinese
                        englishFallback.remove(original)
                    }
                }
                lane.working = false
                lane.inflight = null
                if (lane.viewport.isVisible(source) || notifyOriginal) onChanged()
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
