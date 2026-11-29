package com.example.pddtranslator

object LogStore {
    private val snaps = ArrayList<String>()
    private val pkgs = ArrayList<String>()
    @Synchronized fun add(s: String) {
        snaps.add(s)
        while (snaps.size > 10) snaps.removeAt(0)
    }
    @Synchronized fun last(): String = snaps.lastOrNull() ?: ""
    @Synchronized fun all(): String = snaps.joinToString("\n\n")
    @Synchronized fun count(): Int = snaps.size
    @Synchronized fun clear() { snaps.clear() }
    @Synchronized fun seen(pkg: String) {
        pkgs.remove(pkg)
        pkgs.add(pkg)
        while (pkgs.size > 8) pkgs.removeAt(0)
    }
    @Synchronized fun seenList(): List<String> = ArrayList(pkgs)
}
