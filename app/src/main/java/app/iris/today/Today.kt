package app.iris.today

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What is known about the day, part by part. A part nobody has asked for yet is [Reading.Loading]. */
data class Today(val parts: Map<Part, Reading> = emptyMap()) {
    operator fun get(part: Part): Reading = parts[part] ?: Reading.Loading
    fun with(part: Part, reading: Reading) = Today(parts + (part to reading))
}

/** Where the entries of a day come from. The order decides between entries that begin at the same moment. */
enum class Part { LESSONS, EVENTS, REMINDERS, TIMERS, ALARM, TASKS }

/** How far one part of the day is known. Only [Known] without entries means that there is nothing. */
sealed interface Reading {
    /** The entries that can be shown, also when they are not from now. */
    val entries: List<DayEntry> get() = emptyList()

    data object Loading : Reading
    /** The user never set it up, so nobody misses it. */
    data object NotSetUp : Reading
    data class Known(override val entries: List<DayEntry>, val asOf: Instant) : Reading
    /** It is set up and could not be read; [last] is what it said before, if it did since the app started. */
    data class Unreadable(val why: Why, val last: Known? = null) : Reading {
        override val entries: List<DayEntry> get() = last?.entries.orEmpty()
    }

    enum class Why {
        /** A login or a permission is not accepted: the user has to do something. */
        NO_ACCESS,
        /** It may work the next time. */
        NOT_REACHED,
    }
}

/** One thing of the day, whatever kind it is. Times stay moments; they become text where they are shown. */
data class DayEntry(val part: Part, val title: String, val time: Time, val mark: Mark? = null, val place: String = "")

/** What is unusual about a lesson. */
enum class Mark { CANCELLED, CHANGED, EXAM, IRREGULAR }

sealed interface Time {
    /** From [begin] to [end], or only the one moment. */
    data class At(val begin: Instant, val end: Instant? = null) : Time
    /** Whole days, or for a task some time until the end of [day]. */
    data class On(val day: LocalDate, val last: LocalDate = day) : Time
}

internal fun DayEntry.day(zone: ZoneId): LocalDate = when (time) {
    is Time.At -> time.begin.atZone(zone).toLocalDate()
    is Time.On -> time.day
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
