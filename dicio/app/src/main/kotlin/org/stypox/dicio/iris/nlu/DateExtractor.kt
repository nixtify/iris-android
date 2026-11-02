package org.stypox.dicio.iris.nlu

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class Period { NOW, DAY, MORNING, AFTERNOON, EVENING, NEXT_HOURS, WEEK }
data class DateSlot(val date: LocalDate, val period: Period = Period.DAY, val hours: Int? = null)
data class DateExtraction(val slot: DateSlot?, val rest: String, val invalid: Boolean = false)

object DateExtractor {
    private val days = mapOf("montag" to 1, "monday" to 1, "dienstag" to 2, "tuesday" to 2, "mittwoch" to 3, "wednesday" to 3, "donnerstag" to 4, "thursday" to 4, "freitag" to 5, "friday" to 5, "samstag" to 6, "saturday" to 6, "sonntag" to 7, "sunday" to 7)
    fun extract(text: String, today: LocalDate): DateExtraction {
        var rest = text; var slot: DateSlot? = null; var invalid = false
        fun remove(regex: Regex, create: (MatchResult) -> DateSlot?) {
            regex.find(rest)?.let { match -> slot = create(match); invalid = invalid || slot == null; rest = rest.replaceRange(match.range, " ") }
        }
        remove(Regex("(?U)\\b(?:in den nächsten|nächsten|nächste|in the next|over the next|next)\\s+(?:(\\d+)\\s+)?(?:stunden|hours)\\b")) { if (it.groupValues[1].isEmpty()) DateSlot(today, Period.NEXT_HOURS, 6)
            else it.groupValues[1].toIntOrNull()?.takeIf { value -> value in 1..168 }?.let { hours -> DateSlot(today, Period.NEXT_HOURS, hours) } }
        if (slot == null) remove(Regex("(?U)\\b(?:in)\\s+(\\d+)\\s+(?:tagen?|days?)\\b")) { it.groupValues[1].toLongOrNull()?.takeIf { value -> value in 0..36500 }?.let { days -> DateSlot(today.plusDays(days)) } }
        if (slot == null) remove(Regex("(?U)\\b(?:nächste woche|next week)\\b")) { DateSlot(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), Period.WEEK) }
        if (slot == null) remove(Regex("(?U)\\b(?:übermorgen|day after tomorrow|tomorrow|morgen|today|heute|tonight|jetzt|now)\\b")) {
            when (it.value) {
                "übermorgen", "day after tomorrow" -> DateSlot(today.plusDays(2))
                "morgen", "tomorrow" -> DateSlot(today.plusDays(1))
                "tonight" -> DateSlot(today, Period.EVENING)
                "jetzt", "now" -> DateSlot(today, Period.NOW)
                else -> DateSlot(today)
            }
        }
        if (slot == null) remove(Regex("(?U)\\b(?:(?:am|on|next|nächsten) )?(" + days.keys.joinToString("|") + ")\\b")) {
            val day = DayOfWeek.of(days.getValue(it.groupValues[1]))
            DateSlot(today.with(if (it.value.startsWith("next ") || it.value.startsWith("nächsten ")) TemporalAdjusters.next(day) else TemporalAdjusters.nextOrSame(day)))
        }
        val part = Regex("(?U)\\b(?:this )?(?:früh|morgens|vormittag|vormittags|morning|nachmittag|nachmittags|afternoon|abend|abends|evening)\\b").find(rest)
        if (part != null) {
            val period = when { part.value.contains("früh") || part.value.contains("morg") || part.value.contains("morning") || part.value.contains("vormittag") -> Period.MORNING; part.value.contains("nachm") || part.value.contains("afternoon") -> Period.AFTERNOON; else -> Period.EVENING }
            slot = (slot ?: DateSlot(today)).copy(period = period); rest = rest.replaceRange(part.range, " ")
        }
        return DateExtraction(slot, rest.replace(Regex("(?U)\\s+"), " ").trim(), invalid)
    }
}
