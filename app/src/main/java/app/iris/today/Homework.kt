package app.iris.today

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The next day after [day] on which school takes place: the first one with a lesson that is not cancelled. A timetable that says nothing
 * about the days ahead leaves the next one from Monday to Friday.
 */
internal fun Today.nextSchoolDay(day: LocalDate, zone: ZoneId): LocalDate =
    this[Part.LESSONS].entries.filter { it.mark != Mark.CANCELLED }.map { it.day(zone) }.filter { it > day }.minOrNull()
        ?: generateSequence(day.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }

/** The homework that counts at [now]: up to the next day of school, and today's only until the last lesson of today is mostly over. */
internal fun Today.homework(now: Instant, zone: ZoneId): List<DayEntry> {
    val day = now.atZone(zone).toLocalDate()
    val lessons = this[Part.LESSONS].entries.filter { it.day(zone) == day && it.time is Time.At }
    val schoolIsOut = lessons.isNotEmpty() && lessons.all { it.goneAt()!! <= now }
    val from = if (schoolIsOut) day.plusDays(1) else day
    return this[Part.HOMEWORK].entries.filter { it.day(zone) in from..nextSchoolDay(day, zone) }.sortedBy { it.day(zone) }
}
