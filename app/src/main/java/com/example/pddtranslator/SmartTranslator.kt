package com.example.pddtranslator

import android.os.SystemClock
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

class SmartTranslator(private val onChanged: () -> Unit) {
    private val client = Translation.getClient(TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.CHINESE).setTargetLanguage(TranslateLanguage.RUSSIAN).build())
    private val viewport = VisibleTranslationQueue(100)
    private val results = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 600
    }
    private val failures = object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 100
    }
    private var texts: Set<String> = emptySet()
    private var generation = 0L
    private var downloading = false
    var ready = false
        private set
    private var inflight: String? = null
    private var closed = false
    var modelError = false
        private set

    fun start() {
        if (closed || ready || downloading) return
        downloading = true
        modelError = false
        client.downloadModelIfNeeded().addOnCompleteListener { task ->
            if (closed) return@addOnCompleteListener
            downloading = false
            ready = task.isSuccessful
            modelError = !ready
            onChanged()
            if (ready) drain()
        }
    }

    fun retry() {
        failures.clear()
        modelError = false
        if (ready) updateVisibleTexts(texts) else start()
    }

    fun state() = when {
        ready -> "Модель готова. Перевод доступен без интернета."
        downloading -> "Загружается языковая модель… Словарь уже работает."
        modelError -> "Модель не загрузилась. Проверьте интернет и повторите загрузку."
        else -> "Модель ещё не загружена."
    }

    fun updateVisibleTexts(current: Collection<String>) {
        if (closed) return
        texts = LinkedHashSet(current)
        refill()
        if (ready) drain() else if (!modelError && texts.isNotEmpty()) start()
    }

    private fun refill() {
        viewport.replace(texts) { s -> Glossary.translate(s) != null || s in results ||
            isFailed(s) || inflight == s || !Glossary.hasCjk(s) }
    }

    fun clearViewport() {
        generation++
        texts = emptySet()
        viewport.clear()
    }
    fun forgetScreen() {
        clearViewport()
        results.clear()
        failures.clear()
    }

    fun lookup(source: String): String? = Glossary.translate(source) ?: results[source]
    fun isMachine(source: String) = source in results
    fun isFailed(s: String) = failures[s]?.let { SystemClock.elapsedRealtime() - it < 30_000L } == true

    private fun drain() {
        if (closed || !ready || inflight != null) return
        val source = viewport.poll() ?: return
        val ticket = generation
        inflight = source
        val clauses = Glossary.plan(source)
        val tasks = clauses.map { c -> c.known?.let { Tasks.forResult(it) } ?: client.translate(c.source) }
        Tasks.whenAllComplete(tasks).addOnCompleteListener {
            if (closed) return@addOnCompleteListener
            inflight = null
            if (ticket == generation && viewport.isVisible(source)) {
                val ok = tasks.indices.all { i ->
                    val task = tasks[i]
                    task.isSuccessful && !task.result.isNullOrBlank() &&
                        (clauses[i].known != null || (task.result.trim() != clauses[i].source &&
                            Glossary.preservesNumbers(clauses[i].source, task.result)))
                }
                if (ok) results[source] = clauses.indices.joinToString("") { i ->
                    tasks[i].result.trim() + clauses[i].separator
                }.trimEnd() else failures[source] = SystemClock.elapsedRealtime()
                onChanged()
            }
            // Refill after a viewport change or when the first batch of 100 is exhausted.
            if (ticket != generation || viewport.size() == 0) refill()
            drain()
        }
    }

    fun close() {
        closed = true
        forgetScreen()
        client.close()
    }
}
