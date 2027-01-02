package app.iris.today

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What is known about the day, part by part. A part nobody has asked for yet is [Reading.Loading]. */
data class Today(val parts: Map<Part, Reading> = emptyMap()) {
    operator fun get(part: Part): Reading = parts[part] ?: Reading.Loading
    /** Whether every part has been read as far as [day], or cannot be: the app may have been left open since before that. */
    fun readFor(day: LocalDate, parts: Collection<Part> = Part.entries) = parts.none { part -> this[part].let { it == Reading.Loading || it is Reading.Known && it.last < day } }
    /** This at [day]: what was read for an earlier one is not known any more. An old plan would pass for today's, and an old empty one for a day off. */
    fun at(day: LocalDate) = Today(parts.mapValues { (_, reading) -> if (reading is Reading.Known && reading.last < day) Reading.Loading else reading })
    fun with(part: Part, reading: Reading) = Today(parts + (part to reading))
}

/** Where the entries of a day come from. The order decides between entries that begin at the same moment. */
enum class Part { LESSONS, EVENTS, REMINDERS, TIMERS, ALARM, TASKS, HOMEWORK }

/** How far one part of the day is known. Only [Known] without entries means that there is nothing. */
sealed interface Reading {
    /** The entries that can be shown, also when they are not from now. */
    val entries: List<DayEntry> get() = emptyList()

    data object Loading : Reading
    /** The user never set it up, so nobody misses it. */
    data object NotSetUp : Reading
    /** @param last the last day it tells about; about a later one it knows nothing. */
    data class Known(override val entries: List<DayEntry>, val asOf: Instant, val last: LocalDate = LocalDate.MAX) : Reading
    /** It is set up and could not be read; [last] is what it said before, if it did since the app started. */
    data class Unreadable(val why: Why, val last: Known? = null) : Reading {
        override val entries: List<DayEntry> get() = last?.entries.orEmpty()
    }

    enum class Why {
        /** A login or a permission is not accepted: the user has to do something. */
        NO_ACCESS,
        /** It may work the next time. */
        NOT_REACHED,
        /** The one who has it does not give it out. Nothing the user could do about it. */
        NOT_SHARED,
        /** A timer of Iris rings first, and Android names only the first of all. Over when the timer is. */
        BEHIND_TIMER,
    }
}

/** One thing of the day, whatever kind it is. Times stay moments; they become text where they are shown. */
data class DayEntry(val part: Part, val title: String, val time: Time, val mark: Mark? = null, val place: String = "")

/** What is unusual about a lesson; an exam may also be one of which only the day is known. */
enum class Mark { CANCELLED, CHANGED, EXAM, IRREGULAR }

sealed interface Time {
    /** From [begin] to [end], or only the one moment. */
    data class At(val begin: Instant, val end: Instant? = null) : Time
    /** Whole days, or for a task or homework some time until the end of [day]. */
    data class On(val day: LocalDate, val last: LocalDate = day) : Time
}

internal fun DayEntry.day(zone: ZoneId): LocalDate = when (time) {
    is Time.At -> time.begin.atZone(zone).toLocalDate()
    is Time.On -> time.day
}

/** Whether any of it lies in [day], also when it began before. */
internal fun DayEntry.touches(day: LocalDate, zone: ZoneId): Boolean = when (time) {
    is Time.At -> day(zone) == day || day(zone) < day && time.end != null && time.end > day.atStartOfDay(zone).toInstant()
    is Time.On -> day in time.day..time.last
}

/** From when on an entry with a time is no longer what comes next: a moment once it is there, the rest when it is mostly over. */
internal fun DayEntry.goneAt(): Instant? {
    val at = time as? Time.At ?: return null
    val end = at.end ?: return at.begin
    // an exam counts until its last minute, as it does for "which lesson is it now?"
    return if (mark == Mark.EXAM) end else at.begin + Duration.between(at.begin, end).multipliedBy(MOSTLY_OVER_PERCENT).dividedBy(100)
}

/** With this much of it over, a lesson or an appointment no longer counts as now; the next one is meant. */
internal const val MOSTLY_OVER_PERCENT = 80L
