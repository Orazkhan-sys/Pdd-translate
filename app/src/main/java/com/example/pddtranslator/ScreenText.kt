package com.example.pddtranslator

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

internal data class Label(val source: String, val rect: Rect, val element: String,
                          val scrollGroup: String?, val navigation: Boolean) {
    val sceneKey = element + "|" + rect.left / 8 + "," + rect.top / 8 + "|" + digits.replace(source, "#")
    companion object { private val digits = Regex("[0-9０-９]+") }
}

internal class ScreenText(private val density: Float) {
    data class Frame(val labels: List<Label>, val pane: String)
    private val parts = mutableListOf<SentenceComposer.Part>()
    private val tabs = mutableSetOf<String>()
    private val markers = linkedSetOf<String>()
    private val exact = hashSetOf<Pair<String, Rect>>()
    private var visited = 0
    private var group = 0

    companion object {
        private val tabText = setOf("首页", "聊天", "个人中心", "分类", "购物车", "推荐", "订单")
        fun isTab(node: AccessibilityNodeInfo): Boolean {
            val id = node.viewIdResourceName?.substringAfterLast('/')?.lowercase().orEmpty()
            return node.className?.toString()?.contains("Tab", true) == true ||
                id.contains("tab") || id.contains("bottom_nav") ||
                ((node.isClickable || node.isSelected) && (node.text ?: node.contentDescription)?.toString() in tabText)
        }
        @Suppress("DEPRECATION")
        fun release(node: AccessibilityNodeInfo) {
            if (Build.VERSION.SDK_INT < 33) node.recycle()
        }
    }

    fun read(root: AccessibilityNodeInfo): Frame {
        val bounds = Rect().also(root::getBoundsInScreen)
        walk(root, bounds, "0", 0, 0, null, false)
        val pieces = SentenceComposer.compose(parts, density, bounds.width())
        val labels = pieces.map { p ->
            val first = p.members.first()
            Label(p.source, Rect(p.left, p.top, p.right, p.bottom),
                p.members.joinToString("+") { it.identity }, first.scrollGroup, first.identity in tabs)
        }
        // Overlapping peers can both be marked visible during a page animation.
        // Suppress the ambiguous pair until the next hierarchy unambiguously identifies the label.
        val ambiguous = HashSet<Label>()
        for (i in labels.indices) {
            val a = labels[i]
            for (j in i + 1 until labels.size) {
                val b = labels[j]
                if (b.rect.top >= a.rect.bottom) break
                if (a.source == b.source) continue
                val w = minOf(a.rect.right, b.rect.right) - maxOf(a.rect.left, b.rect.left)
                val h = minOf(a.rect.bottom, b.rect.bottom) - maxOf(a.rect.top, b.rect.top)
                if (w > 0 && h > 0 && w.toLong() * h >= 0.72 * minOf(
                        a.rect.width().toLong() * a.rect.height(), b.rect.width().toLong() * b.rect.height())) {
                    ambiguous.add(a)
                    ambiguous.add(b)
                }
            }
        }
        return Frame(labels.filterNot { it in ambiguous }, markers.joinToString("|"))
    }

    private fun walk(node: AccessibilityNodeInfo, clip: Rect, path: String, depth: Int, parent: Int,
                     scroll: String?, insideTab: Boolean): Boolean {
        if (++visited > 3500 || depth > 60 || node.isPassword || node.isEditable ||
            node.className?.toString()?.endsWith("EditText") == true ||
            (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive)) return false
        val rect = Rect().also(node::getBoundsInScreen)
        val visible = Rect(rect)
        if (!node.isVisibleToUser || !visible.intersect(clip)) return false
        val id = node.viewIdResourceName.orEmpty()
        val tab = insideTab || isTab(node)
        if (Build.VERSION.SDK_INT >= 28) node.paneTitle?.toString()?.takeIf { it.isNotBlank() }?.let { markers.add(it) }
        if (tab && node.isSelected) markers.add("tab/" + (node.text ?: node.contentDescription ?: id))
        val scrollKey = if (node.isScrollable) path else scroll
        val childGroup = if (node.childCount > 1 || node.isClickable || node.isScrollable) ++group else parent
        val childClip = if (node.isScrollable) visible else clip
        var hasChildText = false
        for (i in 0 until node.childCount) {
            if (visited >= 3500) break
            val child = node.getChild(i) ?: continue
            try {
                if (walk(child, childClip, "$path/$i", depth + 1, childGroup, scrollKey, tab)) hasChildText = true
            } finally { release(child) }
        }
        // Prefer actual children to an accessibility summary repeating their entire card.
        if (hasChildText || visible.width() < 5 || visible.height() < 5) return hasChildText
        val cls = node.className?.toString().orEmpty()
        val source = AccessibilityTextFilter.candidate(node.text?.toString().orEmpty(),
            node.contentDescription?.toString().orEmpty(), cls, id, node.childCount,
            visible.width(), visible.height(), density) ?: return false
        if (!exact.add(source to visible)) return true
        val identity = "$path@$id"
        if (tab) tabs.add(identity)
        parts.add(SentenceComposer.Part(source, parent,
            node.text != null && (cls.endsWith("TextView") || node.childCount == 0),
            node.isClickable, visible.left, visible.top, visible.right, visible.bottom, identity, scrollKey))
        return true
    }
}
