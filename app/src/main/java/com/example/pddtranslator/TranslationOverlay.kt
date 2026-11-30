package com.example.pddtranslator

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** A pass-through drawing surface and a separate, small touch target for the bilingual reader. */
internal class TranslationOverlay(private val context: Context, private val onReader: () -> Unit) {
    data class Entry(val rect: Rect, val source: String, val russian: String?, val machine: Boolean, val failed: Boolean)
    private val wm = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density + .5f).toInt()
    private fun white(radius: Int) = GradientDrawable().apply {
        setColor(Color.WHITE); cornerRadius = dp(radius).toFloat()
    }
    private fun params(w: Int, h: Int, gravity: Int, extra: Int = 0) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or extra,
        PixelFormat.TRANSLUCENT
    ).apply {
        this.gravity = gravity
        flags = flags or WindowManager.LayoutParams.FLAG_SECURE
    }

    private val drawing = OverlayView(context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val button = Button(context).apply {
        text = "中 / RU"; isAllCaps = false; textSize = 13f
        minWidth = 0; minimumWidth = 0; setPadding(dp(9), 0, dp(9), 0)
        contentDescription = "Оригинал и полный перевод"
        setOnClickListener { onReader() }
    }
    private val brand = ImageView(context).apply {
        setImageResource(R.drawable.google_translate_attribution)
        contentDescription = "Powered by Google Translate"
        setBackgroundColor(Color.WHITE); setPadding(dp(4), dp(2), dp(4), dp(2))
    }
    private var reader: LinearLayout? = null
    private var list: LinearLayout? = null
    private var scroll: ScrollView? = null
    val readerOpen get() = reader != null
    private var rows: List<Entry> = emptyList()

    private fun attach(view: View, parameters: WindowManager.LayoutParams) {
        if (view.parent == null) wm.addView(view, parameters)
    }
    private fun detach(view: View?) {
        if (view != null && view.parent != null) wm.removeViewImmediate(view)
    }

    fun show(entries: List<Entry>) {
        if (entries == rows) return
        val previousSources = rows.map { it.source }
        rows = entries
        if (entries.isEmpty()) { clear(); return }
        if (drawing.parent == null) {
            val lp = params(-1, -1, Gravity.TOP or Gravity.START, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            attach(drawing, lp)
        }
        drawing.show(entries.mapNotNull { entry -> entry.russian?.let { OverlayView.Item(entry.rect, it) } })
        val buttonParams = params(-2, dp(48), Gravity.END or Gravity.CENTER_VERTICAL)
        attach(button, buttonParams)
        if (entries.any { it.machine }) {
            val badgeParams = params(dp(184), dp(20), Gravity.BOTTOM or Gravity.END, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            attach(brand, badgeParams)
        } else detach(brand)
        if (readerOpen) {
            if (previousSources == entries.map { it.source }) renderReader() else dismissReader()
        }
    }

    fun openReader() {
        if (readerOpen || rows.isEmpty()) return
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = white(16)
            elevation = dp(8).toFloat()
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val title = TextView(context).apply { text = "Оригинал и перевод"; textSize = 18f; setTextColor(Color.BLACK) }
        heading.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(Button(context).apply { text = "Закрыть"; isAllCaps = false; setOnClickListener { dismissReader() } })
        box.addView(heading)
        list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(context).also { it.addView(list) }
        box.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        reader = box
        renderReader()
        val height = (context.resources.displayMetrics.heightPixels * 0.53f).toInt()
        attach(box, params(-1, height, Gravity.BOTTOM))
    }

    private fun renderReader() {
        val target = list ?: return
        val pos = scroll?.scrollY ?: 0
        target.removeAllViews()
        for (entry in rows) {
            fun line(textValue: String, size: Float, color: Int) = TextView(context).apply {
                text = textValue; textSize = size; setTextColor(color)
            }
            target.addView(line(entry.source, 14f, Color.DKGRAY).apply { setPadding(0, dp(10), 0, dp(3)) })
            val translation = entry.russian ?: if (entry.failed) "Полный перевод недоступен" else "Перевод пока недоступен"
            target.addView(line(translation, 17f, Color.BLACK))
            if (entry.machine) target.addView(ImageView(context).apply {
                setImageResource(R.drawable.google_translate_attribution); contentDescription = "Powered by Google Translate"
                scaleType = ImageView.ScaleType.FIT_START
            }, LinearLayout.LayoutParams(dp(176), dp(16)))
        }
        scroll?.post { scroll?.scrollTo(0, pos) }
    }

    fun dismissReader() { detach(reader); reader = null; list = null; scroll = null }
    fun clear() {
        rows = emptyList()
        dismissReader()
        drawing.clear()
        detach(drawing); detach(button); detach(brand)
    }
    fun close() = clear()
}
