package org.stypox.dicio.iris.nlu

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class Period { NOW, DAY, MORNING, AFTERNOON, EVENING, NEXT_HOURS, WEEK }
data class DateSlot(val date: LocalDate, val period: Period = Period.DAY, val hours: Int? = null, val days: Int = 1)
data class DateExtraction(val slot: DateSlot?, val rest: String, val invalid: Boolean = false)

object DateExtractor {
    private val days = mapOf("montag" to 1, "monday" to 1, "dienstag" to 2, "tuesday" to 2, "mittwoch" to 3, "wednesday" to 3, "donnerstag" to 4, "thursday" to 4, "freitag" to 5, "friday" to 5, "samstag" to 6, "saturday" to 6, "sonntag" to 7, "sunday" to 7)
    private val months = mapOf("januar" to 1, "january" to 1, "februar" to 2, "february" to 2, "märz" to 3, "march" to 3, "april" to 4, "mai" to 5, "may" to 5, "juni" to 6, "june" to 6,
        "juli" to 7, "july" to 7, "august" to 8, "september" to 9, "oktober" to 10, "october" to 10, "november" to 11, "dezember" to 12, "december" to 12)
    private val monthNames = months.keys.joinToString("|")
    private val weekdayWords = nluRegex("\\b(?:am |on |den )?(?:" + days.keys.joinToString("|") + ")\\b,?")

    /** Next date with this day/month on or after [today] (or the given year); null if it does not exist. */
    private fun calendarDate(today: LocalDate, day: Int, month: Int, year: Int?): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        fun make(y: Int) = try { LocalDate.of(y, month, day) } catch (_: Exception) { null }
        if (year != null) return make(year)?.takeIf { it.year in 2000..2100 }
        val thisYear = make(today.year) ?: return null
        return if (thisYear.isBefore(today)) make(today.year + 1) else thisYear
    }

    fun extract(text: String, today: LocalDate): DateExtraction {
        var rest = text; var slot: DateSlot? = null; var invalid = false
        fun remove(regex: Regex, create: (MatchResult) -> DateSlot?) {
            regex.find(rest)?.let { match -> slot = create(match); invalid = invalid || slot == null; rest = rest.replaceRange(match.range, " ") }
        }
        remove(nluRegex("\\b(?:in den nächsten|nächsten|nächste|in the next|over the next|next)\\s+(?:(\\d+)\\s+)?(?:stunden|hours)\\b")) { if (it.groupValues[1].isEmpty()) DateSlot(today, Period.NEXT_HOURS, 6)
            else it.groupValues[1].toIntOrNull()?.takeIf { value -> value in 1..168 }?.let { hours -> DateSlot(today, Period.NEXT_HOURS, hours) } }
        if (slot == null) remove(nluRegex("\\b(?:(?:in den|in the|über die|für die|over the|for the)\\s+)?(?:nächsten|kommenden|next)\\s+(\\d+)\\s+(?:tagen?|days?)\\b")) {
            it.groupValues[1].toIntOrNull()?.takeIf { n -> n in 1..14 }?.let { n -> DateSlot(today, Period.DAY, days = n) } }
        // explicit dates: "12. November", "12.11.", "November 12th", "am Donnerstag den 12."
        if (slot == null) remove(nluRegex("\\b(?:am |on |den |the )?(\\d{1,2})(?:\\.|st|nd|rd|th)?\\s*(?:of\\s+)?(" + monthNames + ")(?:\\s+(\\d{4}))?\\b")) {
            calendarDate(today, it.groupValues[1].toInt(), months.getValue(it.groupValues[2]), it.groupValues[3].toIntOrNull())?.let { d -> DateSlot(d) } }
        if (slot == null) remove(nluRegex("\\b(?:on )?(" + monthNames + ")\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?\\b")) {
            calendarDate(today, it.groupValues[2].toInt(), months.getValue(it.groupValues[1]), it.groupValues[3].toIntOrNull())?.let { d -> DateSlot(d) } }
        if (slot == null) remove(nluRegex("\\b(?:am |den )?(\\d{1,2})\\.(\\d{1,2})(?:\\.(\\d{4})?)?(?![\\d:])(?!\\s*(?:uhr|h)\\b)")) {
            calendarDate(today, it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toIntOrNull())?.let { d -> DateSlot(d) } }
        if (slot == null) remove(nluRegex("\\b(?:am|den)\\s+(?:(?:" + days.keys.joinToString("|") + ")\\s+(?:den\\s+)?)?(\\d{1,2})(?!\\d)(?!\\s*(?:uhr|h|minuten|stunden|prozent|grad|mal|euro)\\b)")) {
            val day = it.groupValues[1].toInt(); val thisMonth = calendarDate(today, day, today.monthValue, today.year)
            (if (thisMonth != null && !thisMonth.isBefore(today)) thisMonth else generateSequence(today.plusMonths(1).withDayOfMonth(1)) { m -> m.plusMonths(1) }.take(12).firstNotNullOfOrNull { m -> calendarDate(today, day, m.monthValue, m.year) })?.let { d -> DateSlot(d) } }
        if (slot != null && rest.contains(weekdayWords)) rest = rest.replace(weekdayWords, " ") // "Donnerstag den 12." is one date, not two
        if (slot == null) remove(nluRegex("\\b(?:(?:am|dieses|this|next|nächstes) )?(?:wochenende|weekend)\\b")) {
            val sat = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
            if (today.dayOfWeek == DayOfWeek.SUNDAY) DateSlot(today) else DateSlot(sat, Period.DAY, days = 2) }
        if (slot == null) remove(nluRegex("\\b(?:in)\\s+(\\d+)\\s+(?:tagen?|days?)\\b")) { it.groupValues[1].toLongOrNull()?.takeIf { value -> value in 0..36500 }?.let { days -> DateSlot(today.plusDays(days)) } }
        if (slot == null) remove(nluRegex("\\b(?:(?:in|für|über) (?:der|die|den) )?(?:nächste|nächsten|kommende|kommenden) woche\\b|\\b(?:in the (?:next|coming) week|over the next week|next week)\\b")) { DateSlot(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)), Period.WEEK) }
        if (slot == null) remove(nluRegex("\\b(?:(?:in|für|über) (?:der|die|den) )?(?:diese|dieser|diesen) woche\\b|\\bthis week\\b")) { DateSlot(today, Period.WEEK) }
        // Filen fork: the past, for history questions ("was kam gestern raus", "what aired last Monday").
        if (slot == null) remove(nluRegex("\\b(?:vorgestern|day before yesterday)\\b")) { DateSlot(today.minusDays(2)) }
        if (slot == null) remove(nluRegex("\\b(?:gestern|yesterday)\\b")) { DateSlot(today.minusDays(1)) }
        if (slot == null) remove(nluRegex("\\b(?:vor\\s+(\\d+)\\s+tagen?|(\\d+)\\s+days?\\s+ago)\\b")) {
            (it.groupValues[1].ifEmpty { it.groupValues[2] }).toLongOrNull()?.takeIf { n -> n in 1..3650 }?.let { n -> DateSlot(today.minusDays(n)) } }
        if (slot == null) remove(nluRegex("\\b(?:letzte|letzter|vergangene|vergangener|last|past)\\s+(?:woche|week)\\b")) { DateSlot(today.minusDays(7), Period.WEEK) }
        if (slot == null) remove(nluRegex("\\b(?:letzten|letzte|vergangenen|last)\\s+(" + days.keys.joinToString("|") + ")\\b")) {
            DateSlot(today.with(TemporalAdjusters.previous(DayOfWeek.of(days.getValue(it.groupValues[1]))))) }
        if (slot == null) remove(nluRegex("\\b(?:übermorgen|day after tomorrow|tomorrow|morgen|today|heute|tonight|jetzt|now)\\b")) {
            when (it.value) {
                "übermorgen", "day after tomorrow" -> DateSlot(today.plusDays(2))
                "morgen", "tomorrow" -> DateSlot(today.plusDays(1))
                "tonight" -> DateSlot(today, Period.EVENING)
                "jetzt", "now" -> DateSlot(today, Period.NOW)
                else -> DateSlot(today)
            }
        }
        if (slot == null) remove(nluRegex("\\b(?:(?:am|on|next|nächsten) )?(" + days.keys.joinToString("|") + ")\\b")) {
            val day = DayOfWeek.of(days.getValue(it.groupValues[1]))
            DateSlot(today.with(if (it.value.startsWith("next ") || it.value.startsWith("nächsten ")) TemporalAdjusters.next(day) else TemporalAdjusters.nextOrSame(day)))
        }
        val part = nluRegex("\\b(?:this )?(?:früh|morgens|vormittag|vormittags|morning|nachmittag|nachmittags|afternoon|abend|abends|evening)\\b").find(rest)
        if (part != null) {
            val period = when { part.value.contains("früh") || part.value.contains("morg") || part.value.contains("morning") || part.value.contains("vormittag") -> Period.MORNING; part.value.contains("nachm") || part.value.contains("afternoon") -> Period.AFTERNOON; else -> Period.EVENING }
            slot = (slot ?: DateSlot(today)).copy(period = period); rest = rest.replaceRange(part.range, " ")
        }
        return DateExtraction(slot, rest.replace(nluRegex("\\s+"), " ").trim(), invalid)
    }
}
