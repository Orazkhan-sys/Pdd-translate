package com.example.pddtranslator

object LogStore {
    private val snaps = ArrayList<String>()
    private val pkgs = ArrayList<String>()
    private val events = LinkedHashMap<String, Int>()

    @Synchronized fun add(s: String) {
        snaps.add(s)
        while (snaps.size > 10) snaps.removeAt(0)
    }
    @Synchronized fun last(): String = snaps.lastOrNull() ?: ""
    @Synchronized fun all(): String = snaps.joinToString("\n\n")
    @Synchronized fun count(): Int = snaps.size
    @Synchronized fun clear() {
        snaps.clear()
        events.clear()
    }
    @Synchronized fun seen(pkg: String) {
        pkgs.remove(pkg)
        pkgs.add(pkg)
        while (pkgs.size > 8) pkgs.removeAt(0)
    }
    @Synchronized fun seenList(): List<String> = ArrayList(pkgs)

    /** Counts of accessibility events actually delivered (diagnostics only). */
    @Synchronized fun countEvent(name: String, amount: Int = 1) {
        events[name] = (events[name] ?: 0) + amount
    }
    @Synchronized fun eventSummary(): String =
        if (events.isEmpty()) "—" else events.entries.joinToString(", ") { it.key + "=" + it.value }
}
