package app.iris.today

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What comes next at one moment. */
data class UpNext(
    /** At most [MOST], the first to come first. */
    val rows: List<Row>,
    /** The calendar was read and has nothing at all today, not even something that is almost over, and neither has any other part. */
    val free: Boolean,
    /** The parts that are set up and could not be read: without a word a missing timetable looks like a day off. */
    val unreadable: Map<Part, Reading.Unreadable>,
) {
    /** @param tomorrow the entry is not today's, and has to say so. */
    data class Row(val entry: DayEntry, val tomorrow: Boolean = false)

    companion object {
        const val MOST = 3

        /**
         * What is going on and not yet mostly over, then what begins next, then what has the whole day, then the tasks that are due. When
         * nothing with a time and no task is left today, the alarm follows and then tomorrow, up to the first thing that takes place. Homework
         * comes last.
         * Depends on nothing but what is [read], [now] and [zone].
         */
        fun of(read: Today, now: Instant, zone: ZoneId): UpNext {
            val day = now.atZone(zone).toLocalDate()
            val today = read.at(day)
            val all = today.parts.values.flatMap { it.entries }
            val timed = all.timedOn(day, now, zone)
            val whole = all.wholeDay(day, zone)
            val tasks = all.dueTasks(day, zone)
            val homework = today.homework(now, zone).map { Row(it, tomorrow = it.day(zone) == day.plusDays(1)) }
            val rows = (timed + whole + tasks).map { Row(it) }
            // What is still being read may belong to today, and a row that comes and goes again is worse than one that comes late.
            val nothingLeft = timed.isEmpty() && tasks.isEmpty()
            val unreadable = Part.entries.mapNotNull { part -> (today[part] as? Reading.Unreadable)?.takeIf { it.why !in OnlyInTheWholeDay }?.let { part to it } }.toMap()
            return UpNext(
                rows = ((if (nothingLeft && today.readFor(day.plusDays(1))) rows + tomorrow(all, day.plusDays(1), now, zone) else rows) + homework).take(MOST),
                free = nothingLeft && today.readFor(day) && unreadable.isEmpty() && today[Part.EVENTS] is Reading.Known && all.none { it.part != Part.ALARM && it.touches(day, zone) },
                unreadable = unreadable,
            )
        }

        /**
         * When [of] may next say something else although nothing new was read: an entry is mostly over, a moment has come, or the day ends.
         * Never now or earlier.
         */
        fun changesAt(today: Today, now: Instant, zone: ZoneId): Instant {
            val midnight = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
            return today.parts.values.flatMap { it.entries }.mapNotNull { it.goneAt() }.filter { it > now && it < midnight }.minOrNull() ?: midnight
        }

        /** Nothing the user could do something about. */
        private val OnlyInTheWholeDay = setOf(Reading.Why.NOT_SHARED, Reading.Why.BEHIND_TIMER)

        /** What the evening tells about the next [day]: the alarm, and everything up to the first thing that takes place. */
        private fun tomorrow(all: List<DayEntry>, day: LocalDate, now: Instant, zone: ZoneId): List<Row> {
            val (alarm, rest) = all.timedOn(day, now, zone).partition { it.part == Part.ALARM }
            // A first lesson that is cancelled is worth knowing, and so is when the day then begins.
            val begins = rest.indexOfFirst { it.mark != Mark.CANCELLED }
            val first = if (begins < 0) rest else rest.take(begins + 1)
            val whole = if (begins < 0) all.wholeDay(day, zone).take(1) else emptyList()
            return ((alarm + first).sortedWith(byBegin) + whole).map { Row(it, tomorrow = true) }
        }

        /** What has a time, belongs to [day] or is still going on in it, and still counts, the first to begin first. */
        internal fun List<DayEntry>.timedOn(day: LocalDate, now: Instant, zone: ZoneId) =
            filter { e -> e.goneAt().let { it != null && it > now } && (e.day(zone) == day || (e.day(zone) < day && e.goneAt()!! > day.atStartOfDay(zone).toInstant())) }
                .sortedWith(byBegin)

        internal val byBegin = compareBy<DayEntry>({ (it.time as Time.At).begin }, { it.part })

        /** The tasks that are due on [day] or were before, the longest due first. */
        internal fun List<DayEntry>.dueTasks(day: LocalDate, zone: ZoneId) = filter { it.part == Part.TASKS && it.time is Time.On && !it.time.day.isAfter(day) }.sortedBy { it.day(zone) }

        internal fun List<DayEntry>.wholeDay(day: LocalDate, zone: ZoneId) = filter { it.part != Part.TASKS && it.part != Part.HOMEWORK && it.time is Time.On && it.touches(day, zone) }
    }
}
