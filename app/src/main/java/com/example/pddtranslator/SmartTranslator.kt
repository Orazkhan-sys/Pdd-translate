package com.example.pddtranslator

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.ArrayDeque
import java.util.LinkedHashMap

/** Only translates Accessibility text, never screenshots or images. */
class SmartTranslator(private val onChanged: () -> Unit) {
    private val client: Translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.CHINESE)
            .setTargetLanguage(TranslateLanguage.RUSSIAN)
            .build()
    )
    private val queue = ArrayDeque<String>()
    private val queued = HashSet<String>()
    private val failed = HashSet<String>()
    private val translated = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean = size > 600
    }
    private var downloading = false
    private var ready = false
    private var working = false
    private var closed = false
    private var error: String? = null

    fun start() {
        if (closed || ready || downloading) return
        downloading = true
        error = null
        onChanged()
        client.downloadModelIfNeeded()
            .addOnSuccessListener {
                if (closed) return@addOnSuccessListener
                downloading = false
                ready = true
                onChanged()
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
        error != null -> "Ошибка загрузки модели: $error"
        else -> "Модель ещё не загружена"
    }
    fun translate(raw: String): String? {
        if (closed) return null
        Glossary.translate(raw)?.let { return it }
        val source = raw.trim()
        if (source.isEmpty() || !Glossary.hasCjk(source)) return null
        translated[source]?.let { return it }
        if (source in failed) return null
        if (source !in queued && queue.size < 160) {
            queue.addLast(source)
            queued.add(source)
        }
        if (ready) drain() else if (!downloading && error == null) start()
        return null
    }
    private fun drain() {
        if (closed || !ready || working || queue.isEmpty()) return
        val source = queue.removeFirst()
        working = true
        client.translate(source)
            .addOnSuccessListener { result ->
                if (closed) return@addOnSuccessListener
                val text = result.trim()
                if (text.isNotEmpty() && text != source) translated[source] = text
                else failed.add(source)
                queued.remove(source)
                working = false
                onChanged()
                drain()
            }
            .addOnFailureListener {
                if (closed) return@addOnFailureListener
                failed.add(source)
                queued.remove(source)
                working = false
                onChanged()
                drain()
            }
    }
    fun isFailed(source: String): Boolean = source.trim() in failed
    fun close() {
        closed = true
        queue.clear()
        queued.clear()
        client.close()
    }
}
