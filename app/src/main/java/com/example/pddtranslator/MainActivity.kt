package com.example.pddtranslator

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.view.WindowInsets
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var statusView: TextView
    private lateinit var modelStatusView: TextView
    private lateinit var targetEdit: EditText
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000L)
        }
    }

    private fun prefs() = getSharedPreferences("cfg", Context.MODE_PRIVATE)
    private fun button(label: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = label
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        return b
    }
    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
    }
    private fun copy(text: String) {
        if (text.isEmpty()) {
            Toast.makeText(this, "Лог пока пуст", Toast.LENGTH_SHORT).show()
            return
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("pdd-log", text))
        Toast.makeText(this, "Скопировано: " + text.length + " символов", Toast.LENGTH_SHORT).show()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(pad, pad * 2, pad, pad)
        statusView = TextView(this)
        statusView.textSize = 15f
        root.addView(statusView)
        modelStatusView = TextView(this)
        modelStatusView.textSize = 14f
        root.addView(modelStatusView)
        root.addView(button("Повторить загрузку модели перевода") {
            TranslatorService.instance?.retryTranslationModel()
            refresh()
        })
        root.addView(button("1. Открыть настройки доступности") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(label("Найдите «PDD Переводчик» и включите. Если переключатель серый, разрешите ограниченные настройки приложения."))
        root.addView(label("\n2. Пакет приложения, которое переводим:"))
        targetEdit = EditText(this)
        targetEdit.setSingleLine()
        targetEdit.setText(prefs().getString("target", TranslatorService.DEFAULT_TARGET))
        root.addView(targetEdit)
        root.addView(button("Сохранить пакет") {
            val v = targetEdit.text.toString().trim()
            if (v.isNotEmpty()) {
                prefs().edit().putString("target", v).apply()
                refresh()
            }
        })
        root.addView(label("После включения сервиса откройте Pinduoduo и вернитесь сюда, если перевод не появляется."))
        val cb = CheckBox(this)
        cb.text = "Красные рамки у текста без перевода"
        cb.isChecked = prefs().getBoolean("debug", false)
        cb.setOnCheckedChangeListener { _, checked ->
            prefs().edit().putBoolean("debug", checked).apply()
        }
        root.addView(cb)
        val occlusion = CheckBox(this)
        occlusion.text = "Не рисовать перевод под панелями, шапкой и нижней панелью"
        occlusion.isChecked = prefs().getBoolean("occlusion", true)
        occlusion.setOnCheckedChangeListener { _, checked ->
            prefs().edit().putBoolean("occlusion", checked).apply()
        }
        root.addView(occlusion)
        val grow = CheckBox(this)
        grow.text = "Длинные отзывы: плашка может расти вниз (иначе остаётся в своей рамке)"
        grow.isChecked = prefs().getBoolean("grow", false)
        grow.setOnCheckedChangeListener { _, checked ->
            prefs().edit().putBoolean("grow", checked).apply()
        }
        root.addView(grow)
        val styles = CheckBox(this)
        styles.text = "Оформление как в оригинале: цвета и шрифт берутся с экрана (Android 11+, только на телефоне)"
        styles.isChecked = prefs().getBoolean("styles", true)
        styles.setOnCheckedChangeListener { _, checked ->
            prefs().edit().putBoolean("styles", checked).apply()
        }
        root.addView(styles)
        val expand = CheckBox(this)
        expand.text = "Обрезанный текст («…») раскрывается по нажатию"
        expand.isChecked = prefs().getBoolean("expand", true)
        expand.setOnCheckedChangeListener { _, checked ->
            prefs().edit().putBoolean("expand", checked).apply()
        }
        root.addView(expand)
        val whole = CheckBox(this)
        whole.text = "Нажатие по всему тексту (если выключить, работает только правая часть с «…», а прокрутка по остальному тексту не блокируется)"
        whole.isChecked = prefs().getBoolean("tapWhole", true)
        whole.setOnCheckedChangeListener { _, checked ->
            prefs().edit().putBoolean("tapWhole", checked).apply()
        }
        root.addView(whole)
        root.addView(label("\n3. Лог (для отладки)"))
        root.addView(label("В логе бывают текст экрана оформления заказа, адрес и имя. Не публикуйте его, отправляйте только тем, кому доверяете."))
        root.addView(button("Скопировать последний снимок") { copy(LogStore.last()) })
        root.addView(button("Скопировать все снимки") { copy(LogStore.all()) })
        root.addView(button("Очистить лог и счётчики событий") { LogStore.clear(); refresh() })
        val scroll = ScrollView(this)
        scroll.addView(root)
        // Android 15/16 enforce edge-to-edge on modern target SDKs.
        // Apply system-bar insets so setup and consent controls stay tappable.
        scroll.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                )
            }
            insets
        }
        setContentView(scroll)
    }
    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }
    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }
    private fun refresh() {
        val on = TranslatorService.instance != null
        val seen = LogStore.seenList()
        modelStatusView.text = "Перевод: " + (TranslatorService.instance?.translationStatus()
            ?: "Включите сервис доступности")
        statusView.text = "Сервис: " + (if (on) "включён" else "выключен") +
            "\nЦелевое приложение: " + prefs().getString("target", TranslatorService.DEFAULT_TARGET) +
            "\nНедавно виденные приложения: " + (if (seen.isEmpty()) "—" else seen.joinToString(", ")) +
            "\nСнимков в логе: " + LogStore.count() +
            "\nСобытия Pinduoduo: " + LogStore.eventSummary() +
            "\nЦвета и шрифт с экрана: " + (TranslatorService.instance?.styleStatus() ?: "—")
    }
}
