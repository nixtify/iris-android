package app.iris.local

import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.DurationExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.TimeExtractor
import java.time.ZonedDateTime

/** Reads a concrete future time. Ambiguous dates, DST gaps and missing clock times require a question. */
object ReminderTime {
    data class Parsed(val at: Long, val repeat: String = "")
    fun parse(raw: String, now: ZonedDateTime = ZonedDateTime.now()): Parsed? {
        var t = Normalizer.normalize(raw)
        if (Regex("\\b(?:oder|or|nicht|not)\\b").containsMatchIn(t)) return null
        if (t.startsWith("in ")) {
            val dateUnit = Regex("^in (\\d{1,4}) (tage?n?|days?|wochen?|weeks?)$").matchEntire(t)
            if (dateUnit != null) {
                val n = dateUnit.groupValues[1].toLong()
                if (n !in 1..365) return null
                return Parsed(now.plusDays(n * if (dateUnit.groupValues[2].startsWith("woch") || dateUnit.groupValues[2].startsWith("week")) 7 else 1).toInstant().toEpochMilli())
            }
            val d = DurationExtractor.extract(t) ?: return null
            // Do not silently ignore unsupported or contradictory trailing words.
            if (!Regex("^in (?:\\d{1,4}\\s*(?:stunden?|hours?|minuten?|minutes?|sekunden?|seconds?)(?:\\s+(?:und|and)?\\s*)?)+$").matches(t)) return null
            return Parsed(now.plus(d).toInstant().toEpochMilli())
        }
        val repeat = when {
            Regex("\\b(?:werktags|an werktagen|every weekday|weekdays)\\b").containsMatchIn(t) -> "weekdays"
            Regex("\\b(?:täglich|jeden tag|daily|every day)\\b").containsMatchIn(t) -> "daily"
            Regex("\\b(?:wöchentlich|jede woche|weekly|every week)\\b").containsMatchIn(t) -> "weekly"
            else -> ""
        }
        t = t.replace(Regex("\\b(?:an werktagen|werktags|every weekday|weekdays|täglich|jeden tag|daily|every day|wöchentlich|jede woche|weekly|every week)\\b"), " ").trim()
        val time = TimeExtractor.extract(t)
        if (time.invalid || time.ambiguous || time.time == null) return null
        val date = DateExtractor.extract(time.rest, now.toLocalDate())
        if (date.invalid || (date.slot?.days ?: 1) != 1) return null
        val rest = date.rest.replace(Regex("\\b(?:am|on|um|at|uhr)\\b"), "").trim()
        if (rest.isNotBlank()) return null
        val clockTime = when (date.slot?.period) {
            Period.EVENING -> when (time.time.hour) { in 6..11 -> time.time.plusHours(12); in 18..23 -> time.time; else -> return null }
            Period.AFTERNOON -> when (time.time.hour) { in 1..5 -> time.time.plusHours(12); in 12..17 -> time.time; else -> return null }
            Period.MORNING -> time.time.takeIf { it.hour < 12 } ?: return null
            else -> time.time
        }
        var local = (date.slot?.date ?: now.toLocalDate()).atTime(clockTime)
        if (now.zone.rules.getValidOffsets(local).size != 1) return null
        if (!local.atZone(now.zone).isAfter(now)) {
            if (date.slot != null && repeat.isEmpty()) return null
            local = local.plusDays(if (repeat == "weekly") 7 else 1)
        }
        if (repeat == "weekdays") while (local.dayOfWeek.value > 5) local = local.plusDays(1)
        // Recheck after rolling to the next day: it could cross a DST boundary.
        if (now.zone.rules.getValidOffsets(local).size != 1) return null
        val at = local.atZone(now.zone)
        return Parsed(at.toInstant().toEpochMilli(), repeat)
    }
}
