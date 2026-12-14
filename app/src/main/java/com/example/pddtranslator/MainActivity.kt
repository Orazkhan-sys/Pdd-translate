package com.example.pddtranslator

import android.app.Activity
import android.app.AlertDialog
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * User-facing dashboard. Translation logic stays in TranslatorService.
 * Diagnostics and advanced switches are kept off the main screen.
 */
class MainActivity : Activity() {
    private enum class Page { HOME, SETTINGS, PRIVACY, DIAGNOSTICS, HELP, ABOUT }

    private data class Colors(
        val background: Int,
        val card: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val accentText: Int,
        val border: Int
    )

    private var page = Page.HOME
    private var returningFromAppInfo = false
    private var systemBackCallback: OnBackInvokedCallback? = null
    private var statusView: TextView? = null
    private var modelStatusView: TextView? = null
    private var primaryActionView: Button? = null
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, 1000L)
        }
    }

    private val colors: Colors
        get() {
            val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            return if (night) Colors(
                Color.rgb(16, 22, 31), Color.rgb(31, 40, 51),
                Color.WHITE, Color.rgb(181, 193, 208), Color.rgb(89, 202, 169),
                Color.rgb(12, 33, 33), Color.rgb(65, 77, 91)
            ) else Colors(
                Color.rgb(246, 248, 251), Color.WHITE,
                Color.rgb(26, 40, 57), Color.rgb(94, 112, 131),
                Color.rgb(19, 131, 113), Color.WHITE, Color.rgb(224, 230, 236)
            )
        }

    private fun dp(value: Int): Int = (resources.displayMetrics.density * value + 0.5f).toInt()
    private fun prefs() = getSharedPreferences("cfg", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    private fun installedVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "—"
    } catch (_: Exception) {
        "—"
    }

    private fun rounded(fill: Int, radius: Int = 18, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun title(value: String, sp: Float, strong: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = sp
            setTextColor(colors.text)
            if (strong) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }

    private fun description(value: String, sp: Float = 14f): TextView =
        title(value, sp).apply {
            setTextColor(colors.muted)
            setLineSpacing(dp(3).toFloat(), 1f)
        }

    private fun column(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun add(parent: LinearLayout, child: View, bottom: Int = 0) {
        parent.addView(child, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(bottom) })
    }

    private fun space(parent: LinearLayout, height: Int) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun panel(parent: LinearLayout, content: LinearLayout, bottom: Int = 14) {
        content.setPadding(dp(18), dp(18), dp(18), dp(18))
        content.background = rounded(colors.card, 20, colors.border)
        add(parent, content, bottom)
    }

    private fun action(text: String, primary: Boolean, click: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 15f
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(if (primary) colors.accentText else colors.text)
            background = rounded(if (primary) colors.accent else colors.background, 14,
                if (primary) null else colors.border)
            minHeight = dp(52)
            minimumHeight = dp(52)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            setOnClickListener { click() }
        }

    private fun navigation(text: String, click: () -> Unit): TextView =
        title(text, 15f, true).apply {
            background = rounded(colors.background, 12, colors.border)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnClickListener { click() }
            isClickable = true
            isFocusable = true
        }

    private fun open(page: Page) {
        this.page = page
        render()
    }

    /**
     * Android 13+ may require an extra OS confirmation for APKs installed outside
     * trusted app stores. This is only a hint, never an attempt to change a setting.
     */
    private fun isLikelySideloaded(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return try {
            val installer = packageManager.getInstallSourceInfo(packageName).installingPackageName
            installer !in setOf("com.android.vending", "com.huawei.appmarket",
                "com.sec.android.app.samsungapps")
        } catch (_: Exception) {
            false
        }
    }

    private fun openPublicPolicyIfConfigured() {
        val url = getString(R.string.privacy_policy_url).trim()
        if (!PublicPrivacyPolicy.isValidUrl(url)) {
            Toast.makeText(this, "Публичная политика ещё не опубликована", Toast.LENGTH_LONG).show()
            return
        }
        openWebPage(url)
    }

    private fun openWebPage(url: String) {
        if (!url.startsWith("https://", ignoreCase = true)) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось открыть браузер", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(this, "Откройте специальные возможности в настройках Android",
                Toast.LENGTH_LONG).show()
        }
    }

    private fun openOwnAppInfo() {
        try {
            returningFromAppInfo = true
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)))
        } catch (_: Exception) {
            returningFromAppInfo = false
            Toast.makeText(this, "Откройте настройки → приложения → PDD Переводчик",
                Toast.LENGTH_LONG).show()
        }
    }

    private fun showRestrictedSettingsHelp() {
        AlertDialog.Builder(this)
            .setTitle("Настройка тестовой версии APK")
            .setMessage(
                "Android 13+ может ограничить доступ к экрану для приложений, " +
                "установленных из APK вне магазина. Это защита телефона, а не ошибка переводчика.\n\n" +
                "Если появляется «Доступ запрещён», откройте сведения о PDD Переводчик. " +
                "На Honor нажмите «Приложение ограничено» → «Удалить запрет», " +
                "а на других Android найдите в меню ⋮ пункт «Разрешить ограниченные настройки».\n\n" +
                "Затем вернитесь в переводчик и включите службу в специальных возможностях. " +
                "Если ограничения нет, сразу переходите к включению."
            )
            .setNegativeButton("К спецвозможностям") { _, _ -> openAccessibilitySettings() }
            .setPositiveButton("Сведения о приложении") { _, _ -> openOwnAppInfo() }
            .show()
    }

    private fun requestAccessibilityWithConsent() {
        if (prefs().getBoolean("access_consent", false)) {
            openAccessibilitySettings()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(AccessibilityDisclosure.title)
            .setMessage(AccessibilityDisclosure.message)
            .setNegativeButton("Не согласен", null)
            .setPositiveButton("Согласен") { _, _ ->
                prefs().edit().putBoolean("access_consent", true).apply()
                val needSetupHint = isLikelySideloaded() &&
                    !prefs().getBoolean("sideload_setup_hint_seen", false)
                if (needSetupHint) {
                    prefs().edit().putBoolean("sideload_setup_hint_seen", true).apply()
                    showRestrictedSettingsHelp()
                } else {
                    openAccessibilitySettings()
                }
                refreshStatus()
            }
            .show()
    }

    private fun revokeConsent() {
        AlertDialog.Builder(this)
            .setTitle("Отключить перевод?")
            .setMessage("Сервис будет остановлен, согласие отозвано, а диагностические сведения очищены.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Отключить") { _, _ ->
                prefs().edit().putBoolean("access_consent", false).apply()
                LogStore.clear()
                TranslatorService.instance?.disableSelf()
                open(Page.HOME)
            }
            .show()
    }

    private fun openPinduoduo() {
        val intent = packageManager.getLaunchIntentForPackage(TranslatorService.DEFAULT_TARGET)
        if (intent == null) {
            Toast.makeText(this, "Pinduoduo не найден на устройстве", Toast.LENGTH_LONG).show()
        } else {
            try {
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "Не удалось открыть Pinduoduo", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun primaryAction() {
        if (TranslatorService.instance != null && prefs().getBoolean("access_consent", false)) {
            openPinduoduo()
        } else {
            requestAccessibilityWithConsent()
        }
    }

    private fun home(parent: LinearLayout) {
        add(parent, title("PDD Translator", 30f, true), 3)
        add(parent, description("Китайский и английский → русский"), 24)

        val hero = column()
        add(hero, description("СТАТУС ПЕРЕВОДА", 12f), 9)
        statusView = title("", 23f, true)
        add(hero, statusView!!, 12)
        add(hero, description("Работает только с Pinduoduo. Перевод производится на телефоне."), 17)
        primaryActionView = action("Включить перевод", true) { primaryAction() }
        add(hero, primaryActionView!!)
        panel(parent, hero)

        if (isLikelySideloaded() && TranslatorService.instance == null) {
            add(parent, navigation("Android запрещает доступ? Как включить службу") {
                showRestrictedSettingsHelp()
            }, 13)
        }

        val model = column()
        add(model, title("Языковая модель", 18f, true), 7)
        modelStatusView = description("Проверка состояния…", 13f)
        add(model, modelStatusView!!)
        panel(parent, model)

        val steps = column()
        add(steps, title("Как пользоваться", 18f, true), 9)
        add(steps, description("1. Разрешите доступ через специальные возможности Android.\n" +
            "2. Откройте Pinduoduo.\n" +
            "3. Перевод появится поверх китайских и английских надписей."), 13)
        add(steps, description("Текст внутри фотографий пока не распознаётся.", 13f))
        panel(parent, steps)

        add(parent, navigation("Настройки перевода") { open(Page.SETTINGS) }, 10)
        add(parent, navigation("Помощь и ответы на вопросы") { open(Page.HELP) }, 10)
        add(parent, navigation("Конфиденциальность и разрешения") { open(Page.PRIVACY) }, 10)
        add(parent, navigation("О приложении") { open(Page.ABOUT) }, 10)
        add(parent, navigation("Диагностика") { open(Page.DIAGNOSTICS) }, 12)
        if (prefs().getBoolean("access_consent", false)) {
            add(parent, action("Отключить перевод и отозвать согласие", false) { revokeConsent() }, 12)
        }
        add(parent, description("Независимое приложение. Не связано с Pinduoduo.", 12f))
        refreshStatus()
    }

    private fun setting(parent: LinearLayout, key: String, heading: String, explanation: String, enabled: Boolean) {
        val content = column()
        val toggle = CheckBox(this).apply {
            text = heading
            textSize = 16f
            setTextColor(colors.text)
            isChecked = prefs().getBoolean(key, enabled)
            setOnCheckedChangeListener { _, value ->
                prefs().edit().putBoolean(key, value).apply()
            }
        }
        add(content, toggle, 3)
        add(content, description(explanation, 13f))
        panel(parent, content)
    }

    private fun settings(parent: LinearLayout) {
        add(parent, title("Настройки перевода", 26f, true), 5)
        add(parent, description("Изменения применяются при следующем обновлении экрана Pinduoduo."), 18)
        setting(parent, "occlusion", "Скрывать перевод под панелями",
            "Не показывать старые надписи под открытыми окнами и панелями.", true)
        setting(parent, "styles", "Оформление как в оригинале",
            "Подбирать цвет и шрифт по изображению экрана. Доступно на Android 11+.", true)
        setting(parent, "ocr_badges", "OCR подписей в поисковой выдаче",
            "Необязательно. На Android 11+ локально распознаёт короткие китайские " +
                "торговые подписи, которые Pinduoduo не отдаёт в Accessibility. " +
                "На карточках под фото сначала проверяет словарь, затем переводит новые " +
                "фразы через ML Kit на телефоне. Переводы повторно используются до остановки службы. " +
                "Во время поиска временно обрабатывает снимок экрана в памяти, " +
                "без сохранения и передачи изображения. Может немного замедлить перевод.", false)
        setting(parent, "grow", "Расширять длинные отзывы",
            "Позволять длинным текстам занимать свободное пространство снизу.", false)
        setting(parent, "expand", "Открывать обрезанный текст",
            "Показывать перевод полностью при нажатии на многоточие.", true)
        setting(parent, "tapWhole", "Нажатие по всей плашке",
            "Может мешать прокрутке. Рекомендуется оставить выключенным.", false)
        add(parent, action("Повторить загрузку языковой модели", false) {
            val instance = TranslatorService.instance
            if (instance == null) {
                Toast.makeText(this, "Сначала включите перевод", Toast.LENGTH_SHORT).show()
            } else {
                instance.retryTranslationModel()
                Toast.makeText(this, "Запрошена повторная загрузка", Toast.LENGTH_SHORT).show()
            }
        }, 13)
        if (prefs().getBoolean("access_consent", false)) {
            add(parent, action("Остановить перевод", false) { revokeConsent() })
        }
    }

    private fun privacy(parent: LinearLayout) {
        add(parent, title("Конфиденциальность", 26f, true), 12)
        val section = column()
        add(section, title("Для чего нужен доступ", 18f, true), 8)
        add(section, description("Android Accessibility считывает доступный текст экрана Pinduoduo " +
            "для наложения перевода. На страницах заказа этот текст может включать персональные данные."), 16)
        add(section, title("Как обрабатывается текст", 18f, true), 8)
        add(section, description("Перевод выполняется локально через ML Kit. Для первоначальной загрузки " +
            "языковой модели требуется интернет."), 16)
        add(section, title("Технические сведения Google ML Kit", 18f, true), 8)
        add(section, description("ML Kit может передавать Google технические данные " +
            "об устройстве, версии приложения, использовании языковой модели, ошибках " +
            "и производительности для диагностики и аналитики. " +
            "Исходный экранный текст и перевод обрабатываются локально."), 16)
        add(section, title("Снимки экрана", 18f, true), 8)
        add(section, description("Если включена адаптация оформления, снимки используются временно для " +
            "определения цветов. Если отдельно включён OCR поисковых подписей, " +
            "снимок поисковой выдачи обрабатывается на устройстве для распознавания " +
            "китайского текста. В обоих случаях изображения не сохраняются в файл " +
            "и не отправляются разработчику."), 16)
        add(section, title("Срок хранения и удаление", 18f, true), 8)
        add(section, description("Снимки экрана не сохраняются. Служба хранит переводы и " +
            "краткую техническую диагностику в памяти, пока работает. Они очищаются " +
            "при остановке службы. Настройки хранятся на телефоне до удаления " +
            "данных приложения. Сроки хранения технической телеметрии Google " +
            "регулируются политикой Google, а не этим приложением."), 16)
        add(section, title("Управление разрешением", 18f, true), 8)
        add(section, description("Вы можете отключить службу и отозвать согласие прямо в приложении " +
            "или через настройки специальных возможностей Android. " +
            "PDD Переводчик не создаёт отдельный пользовательский аккаунт."))
        panel(parent, section, 14)
        if (PublicPrivacyPolicy.isValidUrl(getString(R.string.privacy_policy_url))) {
            add(parent, action("Полная политика конфиденциальности", false) {
                openPublicPolicyIfConfigured()
            }, 12)
        } else {
            add(parent, description("Полная публичная политика будет размещена перед выпуском " +
                "приложения в Google Play."), 13)
        }
        add(parent, action("Открыть специальные возможности Android", false) {
            openAccessibilitySettings()
        }, 10)
        if (prefs().getBoolean("access_consent", false)) {
            add(parent, action("Отозвать согласие и удалить диагностику", false) { revokeConsent() })
        }
    }

    private fun help(parent: LinearLayout) {
        add(parent, title("Помощь", 26f, true), 6)
        add(parent, description("Короткие ответы на частые вопросы."), 18)

        val first = column()
        add(first, title("Как начать перевод?", 18f, true), 8)
        add(first, description("На главном экране нажмите «Включить перевод», прочитайте " +
            "объяснение доступа, согласитесь и самостоятельно включите службу " +
            "в специальных возможностях Android."), 16)
        add(first, title("Почему Android не разрешает доступ?", 18f, true), 8)
        add(first, description("При установке тестового APK не из магазина Android 13+ " +
            "может потребовать дополнительное разрешение в сведениях о приложении. " +
            "Это системная защита, и переводчик не может снять её автоматически."), 16)
        add(first, title("Почему перевод появляется с задержкой?", 18f, true), 8)
        add(first, description("После прокрутки приложение проверяет, что текст относится " +
            "к текущей странице. Для новых фраз ML Kit также требуется время. " +
            "Подбор оформления по снимку экрана может увеличить задержку."), 16)
        add(first, title("Почему переводятся не все надписи?", 18f, true), 8)
        add(first, description("Обычно приложение переводит текст, доступный Android через " +
            "специальные возможности. В настройках можно включить отдельное локальное " +
            "OCR для коротких торговых подписей поисковой выдачи. Оно не предназначено " +
            "для перевода фотографий товаров, баннеров или страниц оплаты."), 16)
        add(first, title("Работает ли приложение без интернета?", 18f, true), 8)
        add(first, description("Для загрузки языковых моделей нужен интернет. Китайская модель " +
            "готовится при запуске службы, английская — при появлении английского " +
            "текста. После загрузки перевод выполняется на телефоне. " +
            "Для самого Pinduoduo интернет может требоваться отдельно."), 16)
        add(first, title("Как полностью выключить перевод?", 18f, true), 8)
        add(first, description("На главном экране нажмите «Отключить перевод и отозвать " +
            "согласие». Службу также можно выключить в настройках Android."))
        panel(parent, first, 14)
        add(parent, action("Перейти к настройкам перевода", false) { open(Page.SETTINGS) }, 10)
        add(parent, action("Открыть специальные возможности Android", false) {
            openAccessibilitySettings()
        })
    }

    private fun about(parent: LinearLayout) {
        add(parent, title("О приложении", 26f, true), 6)
        add(parent, description("PDD Translator — перевод китайского и английского на русский."), 18)

        val info = column()
        add(info, title("PDD Translator", 21f, true), 10)
        add(info, description("Установленная версия: " + installedVersion()), 12)
        add(info, title("Независимый продукт", 17f, true), 7)
        add(info, description("Приложение не является официальным продуктом Pinduoduo, " +
            "не связано с его разработчиками и не одобрено ими."), 14)
        add(info, title("Технология перевода", 17f, true), 7)
        add(info, description("Для машинного перевода неизвестных фраз используется " +
            "Google ML Kit On-device Translation (технология Google Translate). " +
            "PDD Переводчик является независимым приложением и не разработан Google."), 9)
        add(info, action("О технологии Google Translate", false) {
            openWebPage("https://translate.google.com")
        }, 14)
        add(info, title("Возможности и ограничения", 17f, true), 7)
        add(info, description("Перевод доступного текста Pinduoduo выполняется на устройстве. " +
            "Дополнительное OCR торговых меток поиска доступно по желанию пользователя. " +
            "Фотографии товаров целиком не переводятся. Названия брендов, моделей " +
            "и размеры не переводятся специально. Автоматический перевод может " +
            "содержать ошибки: проверяйте цены, размеры, доставку и условия возврата " +
            "по китайскому оригиналу перед покупкой."))
        panel(parent, info, 14)
        add(parent, navigation("Как работает приложение") { open(Page.HELP) }, 10)
        add(parent, navigation("Конфиденциальность") { open(Page.PRIVACY) }, 10)
        if (PublicPrivacyPolicy.isValidUrl(getString(R.string.privacy_policy_url))) {
            add(parent, action("Полная политика конфиденциальности", false) {
                openPublicPolicyIfConfigured()
            })
        }
    }

    private fun copyLog(value: String) {
        if (value.isBlank()) {
            Toast.makeText(this, "Диагностика пуста", Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("pdd-diagnostics", value))
        Toast.makeText(this, "Диагностика скопирована", Toast.LENGTH_SHORT).show()
    }

    private fun diagnostics(parent: LinearLayout) {
        add(parent, title("Диагностика", 26f, true), 8)
        add(parent, description("Для проверки ошибок. Журнал не содержит исходного текста заказов, " +
            "но может включать технические данные интерфейса."), 18)

        val section = column()
        add(section, title("Служба перевода", 18f, true), 7)
        add(section, description(TranslatorService.instance?.translationStatus()
            ?: "Сервис выключен"), 11)
        add(section, description(TranslatorService.instance?.overlayLatencyStatus()
            ?: "Замеры задержки доступны только при включённой службе"), 11)
        add(section, description(TranslatorService.instance?.searchCoverageStatus()
            ?: "Счётчики доступного текста появятся после включения службы"), 11)
        add(section, description(TranslatorService.instance?.searchOcrStatus()
            ?: "OCR: служба выключена"), 11)
        add(section, description("События: " + LogStore.eventSummary()), 8)
        add(section, description("Записей в диагностике: " + LogStore.count()))
        panel(parent, section)
        setting(parent, "debug", "Цветные рамки диагностики",
            "Красный — перевод ожидается или не выполнен; зелёный — переведён; " +
                "жёлтый — текст пропущен фильтром или область подписи не подтверждена. " +
                "OCR поисковых подписей " +
                "включается отдельно в настройках.", false)
        add(parent, action("Скопировать последний отчёт", false) { copyLog(LogStore.last()) }, 10)
        add(parent, action("Скопировать все отчёты", false) { copyLog(LogStore.all()) }, 10)
        add(parent, action("Очистить диагностику", false) {
            LogStore.clear()
            TranslatorService.instance?.clearSearchDiagnostics()
            open(Page.DIAGNOSTICS)
        })
    }

    private fun render() {
        statusView = null
        modelStatusView = null
        primaryActionView = null

        val root = column()
        root.setPadding(dp(20), dp(22), dp(20), dp(32))
        root.setBackgroundColor(colors.background)

        if (page != Page.HOME) {
            add(root, navigation("‹  На главную") { open(Page.HOME) }, 21)
        }
        when (page) {
            Page.HOME -> home(root)
            Page.SETTINGS -> settings(root)
            Page.PRIVACY -> privacy(root)
            Page.DIAGNOSTICS -> diagnostics(root)
            Page.HELP -> help(root)
            Page.ABOUT -> about(root)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(colors.background)
            addView(root)
        }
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

    private fun refreshStatus() {
        if (page != Page.HOME) return
        val active = TranslatorService.instance != null &&
            prefs().getBoolean("access_consent", false)
        statusView?.text = if (active) "Перевод включён" else "Перевод выключен"
        modelStatusView?.text = TranslatorService.instance?.translationStatus()
            ?: "Модель будет загружена после включения службы"
        primaryActionView?.text = if (active) "Открыть Pinduoduo" else "Включить перевод"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 13+ routes Back gestures via OnBackInvokedDispatcher.
        // Keep the older onBackPressed override strictly for Android 12 and below.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = OnBackInvokedCallback {
                if (page == Page.HOME) finish() else open(Page.HOME)
            }
            systemBackCallback = callback
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback
            )
        }
        render()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        if (returningFromAppInfo) {
            returningFromAppInfo = false
            AlertDialog.Builder(this)
                .setTitle("Продолжить настройку перевода")
                .setMessage("Если вы сняли ограничение Android, теперь включите " +
                    "PDD Переводчик в разделе специальных возможностей.")
                .setNegativeButton("Позже", null)
                .setPositiveButton("Открыть спецвозможности") { _, _ ->
                    openAccessibilitySettings()
                }
                .show()
        }
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            systemBackCallback?.let {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)
            }
            systemBackCallback = null
        }
        super.onDestroy()
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Used only on Android 12 and earlier for legacy Back navigation")
    override fun onBackPressed() {
        if (page != Page.HOME) open(Page.HOME) else super.onBackPressed()
    }
}
