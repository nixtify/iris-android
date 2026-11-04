package org.stypox.dicio.iris.classic

/**
 * Deterministic German phrase parsing for the no-AI mode. Dicio has no alarm skill, so the few
 * alarm phrases are matched here. Pure Kotlin, covered by unit tests.
 */
object ClassicIntents {
    data class Time(val hour: Int, val minute: Int)

    private val alarmWord = Regex("\\b(wecker|weck mich|aufwecken)\\b")
    // "17 Uhr", "17:30", "7.30 Uhr", "17 Uhr 30"
    private val clock = Regex("\\b(\\d{1,2})\\s*(?::|\\.|uhr)\\s*(\\d{2})?\\b|\\b(\\d{1,2})\\s*uhr\\b")
    private val half = Regex("\\bhalb\\s+(\\d{1,2}|ein|eins|zwei|drei|vier|fünf|sechs|sieben|acht|neun|zehn|elf|zwölf)\\b")
    private val words = mapOf("ein" to 1, "eins" to 1, "zwei" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6,
        "sieben" to 7, "acht" to 8, "neun" to 9, "zehn" to 10, "elf" to 11, "zwölf" to 12)
    private val nextQuery = Regex("\\b(wann|wie spät)\\b.*\\b(wecker|klingelt)\\b|\\bnächste[rn]? wecker\\b")
    // "Timer für 17 Uhr" means an alarm at a clock time; "Timer für 10 Minuten" is a duration
    private val timerClock = Regex("\\btimer\\b.*\\b(um|für|auf)\\b.*\\b\\d{1,2}\\s*(uhr|:)")

    fun wantsNextAlarm(text: String): Boolean = nextQuery.containsMatchIn(text.lowercase())

    /** Returns the alarm time if [text] clearly asks for an alarm at a clock time, else null. */
    fun parseAlarm(text: String): Time? {
        val t = text.lowercase()
        if (!(alarmWord.containsMatchIn(t) || timerClock.containsMatchIn(t))) return null
        if (t.contains("minute") || t.contains("sekunde") || t.contains("stunde ")) {
            if (!timerClock.containsMatchIn(t)) return null
        }
        half.find(t)?.let { m ->
            val v = m.groupValues[1]
            val n = v.toIntOrNull() ?: words[v] ?: return null
            if (n !in 1..12) return null
            return Time(if (n == 1) 0 else n - 1, 30)
        }
        clock.find(t)?.let { m ->
            val h = (m.groupValues[1].ifEmpty { m.groupValues[3] }).toIntOrNull() ?: return null
            val min = m.groupValues[2].toIntOrNull() ?: 0
            if (h in 0..23 && min in 0..59) return Time(h, min)
        }
        return null
    }
}
