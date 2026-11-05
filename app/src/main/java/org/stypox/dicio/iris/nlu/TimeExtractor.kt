package org.stypox.dicio.iris.nlu

import java.time.LocalTime

data class TimeExtraction(val time: LocalTime?, val rest: String, val invalid: Boolean = false, val ambiguous: Boolean = false)
object TimeExtractor {
    fun extract(text: String): TimeExtraction {
        val first = extractSingle(text)
        if (first.time == null) return first
        var rest = first.rest
        var count = 0
        while (true) {
            val next = extractSingle(rest)
            if (next.invalid) return TimeExtraction(null, text, invalid = true)
            if (next.time == null) break
            if (next.time != first.time || ++count >= 16) return TimeExtraction(null, text, ambiguous = true)
            rest = next.rest
        }
        // Also inspect every bare "or seventeen" alternative, including after repeated equal times.
        for (marker in nluRegex("\\b(?:oder|or)\\s+").findAll(first.rest)) {
            val alternative = extractSingle("um " + first.rest.substring(marker.range.last + 1))
            if (alternative.invalid) return TimeExtraction(null, text, invalid = true)
            if (alternative.time != null && alternative.time != first.time)
                return TimeExtraction(null, text, ambiguous = true)
        }
        return first
    }

    private fun extractSingle(text: String): TimeExtraction {
        fun result(match: MatchResult, hour: Int, minute: Int): TimeExtraction =
            if (hour in 0..23 && minute in 0..59) TimeExtraction(LocalTime.of(hour, minute), text.replaceRange(match.range, " "))
            else TimeExtraction(null, text, true)
        nluRegex("\\b(?:halb (\\d{1,2})|half past (\\d{1,2})|(?:viertel nach|quarter past) (\\d{1,2})|(?:viertel vor|quarter to) (\\d{1,2}))\\b").find(text)?.let {
            val values = it.groupValues
            val n = values.drop(1).first { v -> v.isNotEmpty() }.toInt()
            if (n !in 1..12) return TimeExtraction(null, text, true)
            return when { values[1].isNotEmpty() -> result(it, (n + 11) % 12, 30); values[2].isNotEmpty() -> result(it, n % 12, 30); values[3].isNotEmpty() -> result(it, n % 12, 15); else -> result(it, (n + 11) % 12, 45) }
        }
        // Filen fork: spoken "at six thirty" arrives as "at 6 30" after number words became digits.
        nluRegex("\\b(?:um|at|for) (\\d{1,2}) ([0-5]\\d)\\b(?!\\s*(?:min|sek|stund|hours?|minutes?|seconds?|uhr|am|pm|[:.]))").find(text)?.let {
            return result(it, it.groupValues[1].toInt(), it.groupValues[2].toInt())
        }
        nluRegex("\\b(\\d{1,2})(?::|\\.)(\\d{2})(?:\\s*(am|pm|uhr))?\\b|\\b(\\d{1,2})\\s*(uhr|am|pm)(?:\\s+(\\d{1,2}))?\\b|\\b(?:um|at|auf|for) (\\d{1,2})(?!\\s*(?:min|sek|stund|hours?|minutes?|seconds?))(?![\\d:.]|\\s*(?:uhr|am|pm))\\b").find(text)?.let {
            val g = it.groupValues
            var h = (g[1].ifEmpty { g[4].ifEmpty { g[7] } }).toInt()
            val min = g[2].ifEmpty { g[6] }.toIntOrNull() ?: 0
            val suffix = g[3].ifEmpty { g[5] }
            if (suffix == "am" || suffix == "pm") {
                if (h !in 1..12) return TimeExtraction(null, text, true)
                h = h % 12 + if (suffix == "pm") 12 else 0
            }
            return result(it, h, min)
        }
        return TimeExtraction(null, text)
    }
}
