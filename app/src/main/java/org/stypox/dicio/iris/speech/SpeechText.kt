package org.stypox.dicio.iris.speech

/**
 * Makes written text speakable before it reaches any voice: no markdown symbols, dashes read as pauses, common
 * abbreviations and units spelled out. Pure and conservative: ordinary sentences and numbers pass unchanged.
 */
object SpeechText {
    private val de = listOf(
        "z. B." to "zum Beispiel", "z.B." to "zum Beispiel", "d. h." to "das heißt", "d.h." to "das heißt", "u. a." to "unter anderem", "u.a." to "unter anderem",
        "bzw." to "beziehungsweise", "usw." to "und so weiter", "ca." to "circa", "evtl." to "eventuell", "ggf." to "gegebenenfalls", "inkl." to "inklusive", "ggü." to "gegenüber",
        "km/h" to "Kilometer pro Stunde", "°C" to "Grad Celsius", "°F" to "Grad Fahrenheit",
    )
    private val en = listOf(
        "e.g." to "for example", "i.e." to "that is", "etc." to "et cetera", "approx." to "approximately", "km/h" to "kilometers per hour", "mph" to "miles per hour",
        "°C" to "degrees Celsius", "°F" to "degrees Fahrenheit",
    )

    fun clean(raw: String, english: Boolean = false): String {
        var t = raw
        // markdown and code symbols
        t = t.replace(Regex("```[\\s\\S]*?```"), " ").replace("`", "")
        t = t.replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "").replace(Regex("(\\*\\*|__)(.+?)\\1"), "$2").replace(Regex("(?<![\\p{L}\\p{N}])[*_]([^*_\\n]+)[*_](?![\\p{L}\\p{N}])"), "$1")
        t = t.replace(Regex("(?m)^\\s*[-*•]\\s+"), ". ").replace(Regex("\\[([^\\]]+)]\\((?:[^)]+)\\)"), "$1")
        // dashes: a thinking dash is a pause, a range is "bis"/"to", a compound hyphen is a space
        t = t.replace(Regex("(?<=\\d)\\s*[–—-]\\s*(?=\\d)"), if (english) " to " else " bis ")
        t = t.replace(Regex("\\s*[–—]\\s*"), ", ").replace(Regex("\\s+-\\s+"), ", ")
        t = t.replace(Regex("(?<=\\p{L})-(?=\\p{L})"), " ")
        // abbreviations and units
        for ((from, to) in (if (english) en else de)) t = t.replace(from, to, ignoreCase = false)
        t = t.replace(Regex("(?<=\\d)\\s?%"), if (english) " percent" else " Prozent")
        // tidy punctuation
        t = t.replace(Regex("\\.{2,}|…"), ".").replace(Regex("\\s+([,.;:!?])"), "$1").replace(Regex(",\\s*,"), ",").replace(Regex("\\.\\s*\\."), ".").replace(Regex("\\s+"), " ").trim()
        return t.trimStart(',', ' ', '.').ifEmpty { raw.trim() }
    }
}
