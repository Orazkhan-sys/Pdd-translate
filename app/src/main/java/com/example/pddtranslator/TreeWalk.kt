package com.example.pddtranslator

/**
 * The accessibility-tree walk, independent of Android classes so it can be unit-tested.
 *
 * Android reports a view as visible even when a view drawn LATER covers it. Pinduoduo keeps the
 * previous page in the tree under the reviews panel, and rows scroll under the header and the
 * bottom bar. Children are therefore walked front to back, and every content-carrying sibling
 * covers what was drawn before it.
 */
object TreeWalk {
    interface Node {
        val left: Int
        val top: Int
        val right: Int
        val bottom: Int
        val visibleToUser: Boolean
        val scrollable: Boolean
        val clickable: Boolean
        val text: String
        val desc: String
        val cls: String
        val id: String
        val drawingOrder: Int
        val childCount: Int
        fun child(i: Int): Node?
    }

    class Out(
        val depth: Int,
        val box: GrowLimit.Box,
        val vis: GrowLimit.Box,
        val cls: String,
        val id: String,
        val text: String,
        val desc: String,
        val children: Int,
        val groupId: Int,
        val clickable: Boolean
    )

    class State(val occlusion: Boolean) {
        var visited = 0
        var nextGroup = 0
        var occluded = 0
    }

    private fun intersect(a: GrowLimit.Box, b: GrowLimit.Box): GrowLimit.Box? {
        val l = maxOf(a.left, b.left)
        val t = maxOf(a.top, b.top)
        val r = minOf(a.right, b.right)
        val bt = minOf(a.bottom, b.bottom)
        return if (l < r && t < bt) GrowLimit.Box(l, t, r, bt) else null
    }

    private fun contains(a: GrowLimit.Box, b: GrowLimit.Box): Boolean =
        a.left <= b.left && a.top <= b.top && a.right >= b.right && a.bottom >= b.bottom

    /** Returns the node's visible rectangle, or null if it is invisible or fully covered. */
    fun walk(
        n: Node, depth: Int, clip: GrowLimit.Box, out: MutableList<Out>,
        st: State, groupId: Int, coversIn: List<GrowLimit.Box>
    ): GrowLimit.Box? {
        if (depth > 60 || st.visited >= 5000) return null
        st.visited++
        val covers = if (st.occlusion) coversIn else emptyList()
        val box = GrowLimit.Box(n.left, n.top, n.right, n.bottom)
        if (!n.visibleToUser || box.width() <= 0 || box.height() <= 0) return null
        // Do not traverse text outside the viewport. In lazy scrolling lists
        // those nodes can retain obsolete positions after recycling.
        val visible = intersect(box, clip) ?: return null
        for (c in covers) {
            if (contains(c, visible)) {
                st.occluded++
                return null
            }
        }
        // Scrollable containers cut their content at their own bounds.
        var childClip = clip
        if (n.scrollable) childClip = intersect(clip, box) ?: return null

        val count = n.childCount
        // Children of the same container may form one wrapped sentence.
        val childGroup = if (count > 1) ++st.nextGroup else groupId
        val text = n.text
        val desc = n.desc
        if (text.isNotEmpty() || desc.isNotEmpty()) {
            val vis = Occlusion.visiblePart(visible, covers)
            if (vis == null) {
                st.occluded++
            } else {
                out.add(Out(depth, box, vis, n.cls, n.id, text, desc, count, groupId, n.clickable))
            }
        }

        if (count > 0) {
            val kids = ArrayList<Node?>(count)
            for (i in 0 until count) kids.add(n.child(i))
            val order = (0 until count).sortedBy { kids[it]?.drawingOrder ?: it }
            val parts = arrayOfNulls<ArrayList<Out>>(count)
            val above = ArrayList<GrowLimit.Box>(covers)
            for (k in order.indices.reversed()) {
                val i = order[k]
                val child = kids[i] ?: continue
                val sub = ArrayList<Out>()
                val childBox = walk(child, depth + 1, childClip, sub, st, childGroup, above)
                parts[i] = sub
                if (st.occlusion && childBox != null &&
                    (sub.isNotEmpty() || child.clickable) &&
                    childBox.width() >= 24 && childBox.height() >= 24
                ) above.add(childBox)
            }
            for (i in 0 until count) parts[i]?.let { out.addAll(it) }
        }
        return visible
    }
}
