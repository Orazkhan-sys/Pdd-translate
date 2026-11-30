package com.example.pddtranslator

import android.app.Activity
import android.os.Bundle
import android.widget.*

/** Synthetic screens for instrumentation only, excluded from the distribution variant. */
class FixtureActivity : Activity() {
    private lateinit var frame: FrameLayout
    lateinit var action: Button
    private lateinit var a: Button
    private lateinit var b: Button
    private var token = 0
    private fun dp(n: Int) = (resources.displayMetrics.density * n).toInt()
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(42), 0, 0) }
        val tabs = LinearLayout(this)
        a = Button(this).apply { text = "首页"; setOnClickListener { navigate(false) } }
        b = Button(this).apply { text = "个人中心"; setOnClickListener { navigate(true) } }
        tabs.addView(a); tabs.addView(b); box.addView(tabs)
        action = Button(this).apply { text = "分享"; setOnClickListener { isActivated = !isActivated } }
        box.addView(action)
        frame = FrameLayout(this); box.addView(frame, LinearLayout.LayoutParams(-1, dp(190)))
        box.addView(EditText(this).apply { setSingleLine(); setText("测试隐私地址") })
        box.isFocusableInTouchMode = true
        setContentView(box); box.requestFocus()
        navigate(false)
    }
    fun select(second: Boolean) { (if (second) b else a).performClick() }
    private fun navigate(second: Boolean) {
        a.isSelected = !second; b.isSelected = second
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val source = if (second) "48小时发货，不支持退货" else "满100减20"
        page.addView(TextView(this).apply { text = source; textSize = 20f })
        frame.addView(page)
        val ticket = ++token
        frame.postDelayed({
            if (ticket == token) {
                for (i in frame.childCount - 1 downTo 0) if (frame.getChildAt(i) !== page) frame.removeViewAt(i)
            }
        }, 65)
    }
}
