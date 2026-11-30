package com.example.pddtranslator

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("cfg", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var page: LinearLayout
    private lateinit var access: TextView
    private lateinit var model: TextView
    private lateinit var setup: Button
    private lateinit var retry: Button
    private lateinit var launch: Button
    private lateinit var demo: TextView
    private lateinit var diagnostics: TextView
    private val ink = Color.rgb(24, 42, 47)
    private val accent = Color.rgb(0, 90, 87)
    private fun dp(value: Int) = (resources.displayMetrics.density * value + 0.5f).toInt()
    private fun label(value: String, size: Float = 16f) = TextView(this).apply {
        text = value; textSize = size; setTextColor(ink)
        setPadding(0, dp(5), 0, dp(7))
    }
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; setOnClickListener { action() }
    }
    private fun section(value: String) {
        page.addView(label(value, 19f).apply { setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(23), 0, dp(4)) })
    }
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 550) }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.rgb(249, 250, 247)) }
        page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(22), dp(22), dp(30)) }
        scroll.addView(page)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            }
            insets
        }
        setContentView(scroll)
        page.addView(label("Китайский → русский", 29f).apply { setTypeface(typeface, Typeface.BOLD) })
        page.addView(label("Перевод поверх текста в Pinduoduo. Кнопка «中 / RU» в магазине открывает оригинал и полный перевод."))
        section("Доступ к Pinduoduo")
        access = label(""); page.addView(access)
        setup = button("") { if (prefs.getBoolean(TranslatorService.CONSENT, false) && TranslatorService.instance != null)
            revokeDialog() else requestAccess() }
        page.addView(setup)
        section("Языковая модель")
        model = label(""); page.addView(model)
        retry = button("Повторить загрузку") { TranslatorService.instance?.retry(); refresh() }; page.addView(retry)
        page.addView(button("Проверить перевод") {
            val source = "满100减20"
            demo.text = listOf(source, Glossary.translate(source)).joinToString("\n")
            demo.visibility = View.VISIBLE
        })
        demo = label("", 18f).apply {
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply { setColor(Color.rgb(227, 241, 237)); cornerRadius = dp(9).toFloat() }
            visibility = View.GONE
        }; page.addView(demo)
        launch = button("Открыть Pinduoduo") {
            val intent = packageManager.getLaunchIntentForPackage(TranslatorService.DEFAULT_TARGET)
            if (intent != null) startActivity(intent) else Toast.makeText(this, "Pinduoduo не найден на телефоне.", Toast.LENGTH_LONG).show()
        }.apply { setTextColor(Color.WHITE); backgroundTintList = android.content.res.ColorStateList.valueOf(accent) }
        page.addView(launch)
        section("О переводе")
        page.addView(label("Словарь работает сразу. Для остальных фраз приложение использует Google Translate на устройстве. Интернет нужен для загрузки модели. Надписи внутри картинок остаются в оригинале.", 14f))
        page.addView(button("Конфиденциальность и диагностика") { privacyDialog() })
        diagnostics = label("", 13f); page.addView(diagnostics)
    }

    private fun requestAccess() {
        if (prefs.getBoolean(TranslatorService.CONSENT, false)) { openSettings(); return }
        AlertDialog.Builder(this).setTitle("Разрешить чтение текста Pinduoduo?")
            .setMessage("Служба специальных возможностей узнаёт, какое окно активно, и читает видимые надписи Pinduoduo для перевода на русский прямо на телефоне. Поля ввода и пароли пропускаются. Текст экрана не отправляется в сервис перевода. Исходные надписи и перевод хранятся в памяти, пока открыт магазин. Согласие можно отозвать здесь.")
            .setNegativeButton("Отказаться", null)
            .setPositiveButton("Согласен") { _, _ ->
                prefs.edit().putBoolean(TranslatorService.CONSENT, true).apply()
                TranslatorService.instance?.updateConsent()
                if (TranslatorService.instance == null) openSettings() else refresh()
            }.show()
    }
    private fun openSettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    private fun revokeDialog() {
        AlertDialog.Builder(this).setTitle("Отключить перевод?")
            .setMessage("Служба перестанет читать экран, текущий перевод будет очищен.")
            .setNegativeButton("Оставить", null).setPositiveButton("Отключить") { _, _ ->
                prefs.edit().remove(TranslatorService.CONSENT).remove("diagnostics").apply()
                TranslatorService.instance?.run { updateConsent(); disableSelf() }
                refresh()
            }.show()
    }
    private fun privacyDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(10), dp(22), dp(4)) }
        box.addView(label("Перевод обрабатывается на устройстве. Диагностика считает обновления и надписи. Содержимое экрана, введённые данные и список приложений в журнал не записываются.", 14f))
        box.addView(CheckBox(this).apply {
            text = "Включить технические счётчики"
            isChecked = prefs.getBoolean("diagnostics", false)
            setOnCheckedChangeListener { _, value ->
                prefs.edit().putBoolean("diagnostics", value).apply()
                LogStore.enabled = value; refresh()
            }
        })
        box.addView(button("Сбросить счётчики") { LogStore.clear(); refresh() })
        if (prefs.getBoolean(TranslatorService.CONSENT, false)) box.addView(button("Отозвать согласие") { revokeDialog() })
        box.addView(label("Автоматический перевод предоставляется Google Translate. Google не гарантирует точность, надёжность или пригодность перевода для конкретной цели.", 13f))
        box.addView(button("О Google Translate") { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://cloud.google.com/translate"))) })
        AlertDialog.Builder(this).setTitle("Конфиденциальность").setView(box).setPositiveButton("Закрыть", null).show()
    }
    private fun refresh() {
        val consent = prefs.getBoolean(TranslatorService.CONSENT, false)
        val svc = TranslatorService.instance
        val active = consent && svc != null
        fun TextView.update(s: String) { if (text.toString() != s) text = s }
        access.update(when { active -> "Служба включена."; consent -> "Откройте специальные возможности и включите «PDD Переводчик»."; else -> "Для перевода требуется ваше разрешение." })
        setup.update(if (active) "Отключить перевод" else "Настроить доступ")
        model.update(if (active) svc!!.state() else "Загрузка начнётся после включения службы.")
        retry.visibility = if (active && svc?.modelError() == true) View.VISIBLE else View.GONE
        launch.isEnabled = active
        diagnostics.update(if (prefs.getBoolean("diagnostics", false))
            "Обновлений: " + LogStore.scans + " · Переведено: " + LogStore.translated + " из " + LogStore.visible else "")
    }
    override fun onResume() { super.onResume(); tick.run() }
    override fun onPause() { handler.removeCallbacks(tick); super.onPause() }
}
