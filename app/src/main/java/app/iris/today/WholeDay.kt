package app.iris.today

import app.iris.today.UpNext.Companion.byBegin
import app.iris.today.UpNext.Companion.dueTasks
import app.iris.today.UpNext.Companion.timedOn
import app.iris.today.UpNext.Companion.wholeDay
import app.iris.today.UpNext.Row
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** All of the day at one moment, section by section (docs/DESIGN.md, section 11). A section with nothing to say is not among them. */
data class WholeDay(
    /** The next lesson, appointment and reminder of today, or how tomorrow begins when none is left. */
    val next: List<Row> = emptyList(),
    val sections: List<Section> = emptyList(),
) {
    /** The parts a section is made of. Their order is the order on the screen. */
    enum class Kind(val parts: List<Part>) {
        LESSONS(listOf(Part.LESSONS)),
        EVENTS(listOf(Part.EVENTS)),
        DUE(listOf(Part.TASKS, Part.HOMEWORK)),
        RUNNING(listOf(Part.TIMERS, Part.ALARM, Part.REMINDERS)),
    }

    /** @param open the parts that say nothing yet, or not all they should: still being read, or unreadable. */
    data class Section(val kind: Kind, val rows: List<Row>, val open: Map<Part, Reading> = emptyMap())

    companion object {
        /** As many reminders are still "the next ones". */
        private const val REMINDERS = 3
        /** An alarm is named by its day of the week, which says which one only for so long. */
        private const val ALARM_DAYS = 6L

        /** Depends on nothing but what is [read], [now] and [zone], and says something else only when [UpNext.changesAt] says so. */
        fun of(read: Today, now: Instant, zone: ZoneId): WholeDay {
            val day = now.atZone(zone).toLocalDate()
            val today = read.at(day)
            val sections = Kind.entries.map { kind ->
                val rows = kind.parts.flatMap { rows(it, today, now, zone, day) }
                Section(kind, rows, kind.parts.associateWith { today[it] }.filterValues { it == Reading.Loading || it is Reading.Unreadable })
            }
            return WholeDay(next(today, now, zone, day), sections.filter { it.rows.isNotEmpty() || it.open.isNotEmpty() })
        }

        private fun rows(part: Part, today: Today, now: Instant, zone: ZoneId, day: LocalDate): List<Row> {
            val all = today[part].entries
            val ahead by lazy { all.filter { it.time is Time.At && it.time.begin > now }.sortedWith(byBegin) }
            fun List<DayEntry>.rows() = map { Row(it, tomorrow = it.day(zone) == day.plusDays(1)) }
            return when (part) {
                // also what is over: this is the day, not what is left of it
                Part.LESSONS, Part.EVENTS -> (all.wholeDay(day, zone) + all.filter { it.time is Time.At && it.touches(day, zone) }.sortedWith(byBegin)).map { Row(it) }
                Part.TASKS -> all.dueTasks(day, zone).map { Row(it) }
                Part.HOMEWORK -> today.homework(now, zone).rows()
                // one that goes on past midnight runs now all the same
                Part.TIMERS -> ahead.map { Row(it) }
                Part.ALARM -> ahead.filter { it.day(zone) <= day.plusDays(ALARM_DAYS) }.rows()
                Part.REMINDERS -> ahead.filter { it.day(zone) <= day.plusDays(1) }.take(REMINDERS).rows()
            }
        }

        /** Timers and the alarm have their own place further down. */
        private fun next(today: Today, now: Instant, zone: ZoneId, day: LocalDate): List<Row> {
            val kinds = listOf(Part.LESSONS, Part.EVENTS, Part.REMINDERS)
            val all = kinds.flatMap { today[it].entries }
            val left = all.timedOn(day, now, zone)
            if (left.isNotEmpty()) return first(left).map { Row(it) }
            val tomorrow = day.plusDays(1)
            if (!today.readFor(tomorrow, kinds)) return emptyList()
            return first(all.timedOn(tomorrow, now, zone)).ifEmpty { all.wholeDay(tomorrow, zone).take(1) }.map { Row(it, tomorrow = true) }
        }

        /** The first of each kind in [timed], and after a cancelled one also the next that takes place. */
        private fun first(timed: List<DayEntry>): List<DayEntry> = timed.groupBy { it.part }.values.flatMap { of ->
            val takesPlace = of.indexOfFirst { it.mark != Mark.CANCELLED }
            if (takesPlace < 0) of else of.take(takesPlace + 1)
        }.sortedWith(byBegin)
    }
}
