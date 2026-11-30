package com.example.pddtranslator

/** Session counters only. This type cannot accept screen text, package names or input values. */
object LogStore {
    var enabled = false
        set(value) { field = value; if (!value) clear() }
    var scans = 0
        private set
    var visible = 0
        private set
    var translated = 0
        private set
    fun scanned() { if (enabled) scans++ }
    fun frame(total: Int, ready: Int) {
        if (enabled) { visible = total; translated = ready }
    }
    fun clear() { scans = 0; visible = 0; translated = 0 }
}
