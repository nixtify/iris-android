package app.iris.today

import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.objects
import app.iris.today.Reading.Why
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import org.json.JSONObject

private const val WEEK = 7L

/**
 * A part of the day that one of the model's own lookups knows. It is asked the same question and gives the same data, so Today and
 * Iris' answers cannot differ. A new one is added here; what shows the day does not change.
 */
internal enum class Lookup(val part: Part, val action: String) {
    LESSONS(Part.LESSONS, "school.timetable") {
        override fun entries(data: JSONObject, zone: ZoneId) = data.getJSONArray("days").objects().flatMap { day ->
            val date = LocalDate.parse(day.getString("date"))
            day.getJSONArray("lessons").objects().map { DayEntry(part, it.getString("subject"), it.time(date, zone), mark(it.getString("state")), it.getString("room")) } +
                // of some exams the school names only the day
                day.optJSONArray("exams")?.objects().orEmpty().map { DayEntry(part, it.getString("subject").ifBlank { it.getString("kind") }, Time.On(date), Mark.EXAM, it.getString("room")) }
        }
        /** As far as the next day of school may be away, which decides what homework counts. */
        override val days = WEEK
        /** A week may reach past the end of the school year, and then a school may refuse all of it. Today and tomorrow are what counts. */
        override val fewerDays = 2L
    },
    EVENTS(Part.EVENTS, "calendar.show") {
        override fun entries(data: JSONObject, zone: ZoneId) = data.getJSONArray("events").objects().map {
            val date = LocalDate.parse(it.getString("date"))
            // only named when it is another day
            val last = if (it.isNull("end_date")) date else LocalDate.parse(it.getString("end_date"))
            DayEntry(part, it.getString("title"), if (it.getBoolean("all_day")) Time.On(date, last) else it.time(date, zone, last))
        }
        /** Without the permission nobody has set the calendar up. */
        override fun failed(code: HostResult.Code) = if (code == HostResult.Code.DENIED) null else super.failed(code)
    },
    TASKS(Part.TASKS, "task.show") {
        /** Tasks from before stay open; three months are enough to look back. */
        override val before = 90L
        override fun entries(data: JSONObject, zone: ZoneId) =
            data.getJSONArray("tasks").objects().filter { !it.isNull("due") && !it.getBoolean("done") }.map { DayEntry(part, it.getString("title"), Time.On(LocalDate.parse(it.getString("due")))) }
    },
    HOMEWORK(Part.HOMEWORK, "school.homework") {
        override fun entries(data: JSONObject, zone: ZoneId) = data.getJSONArray("homework").objects().filter { !it.isNull("due") && !it.getBoolean("done") }.map {
            DayEntry(part, listOf(it.getString("subject"), it.getString("text")).filter(String::isNotBlank).joinToString(": "), Time.On(LocalDate.parse(it.getString("due"))))
        }
        /** It always begins with today, and the days after it are counted. */
        override fun args(day: LocalDate, locale: Locale) = HostArgs(JSONObject().put("days", WEEK - 1), locale)
        /** The login is refused for the timetable before this, so what is left is a school that does not share its homework. */
        override fun failed(code: HostResult.Code) = if (code == HostResult.Code.DENIED) Why.NOT_SHARED else super.failed(code)
    };

    /** How many days before today still count. */
    protected open val before: Long = 0
    /** How many days are asked about, from today on. */
    protected open val days: Long = 2
    /** How many to ask about instead when those are refused; null when that would be the same question. */
    protected open val fewerDays: Long? = null

    protected abstract fun entries(data: JSONObject, zone: ZoneId): List<DayEntry>

    /** Why it is not known, or null when that is nothing to tell the user. */
    protected open fun failed(code: HostResult.Code): Why? = when (code) {
        HostResult.Code.UNAVAILABLE -> null
        HostResult.Code.DENIED -> Why.NO_ACCESS
        else -> Why.NOT_REACHED
    }

    /** The last day that is taken as known: the one after today. What lies further ahead may still change. */
    fun last(day: LocalDate): LocalDate = day.plusDays(1)

    /** The question about [day] and the ones after it. */
    open fun args(day: LocalDate, locale: Locale) = args(day, days, locale)

    /** The smaller question after [result], or null when there is none or it would not help. */
    fun smaller(result: HostResult, day: LocalDate, locale: Locale): HostArgs? =
        fewerDays?.takeIf { result is HostResult.Failed && result.code == HostResult.Code.DENIED }?.let { args(day, it, locale) }

    private fun args(day: LocalDate, days: Long, locale: Locale) = HostArgs(JSONObject().put("date", "${day.minusDays(before)}").put("days", before + days), locale)

    /** What [result] says about [day], and what was known [until] now when it says nothing. */
    fun reading(result: HostResult, until: Reading, day: LocalDate, now: Instant, zone: ZoneId): Reading = when (result) {
        is HostResult.Ok -> Reading.Known(entries(result.data, zone), now, last(day))
        is HostResult.Failed -> failed(result.code)?.let { Reading.Unreadable(it, until.known()) } ?: Reading.NotSetUp
    }

    private companion object {
        fun JSONObject.time(date: LocalDate, zone: ZoneId, last: LocalDate = date): Time.At {
            val begin = date.atTime(LocalTime.parse(getString("start"))).atZone(zone).toInstant()
            val end = last.atTime(LocalTime.parse(getString("end"))).atZone(zone).toInstant()
            return Time.At(begin, end.takeIf { it > begin })
        }

        fun mark(state: String): Mark? = when (state) {
            "cancelled" -> Mark.CANCELLED
            "changed" -> Mark.CHANGED
            "exam" -> Mark.EXAM
            "irregular" -> Mark.IRREGULAR
            else -> null
        }
    }
}

internal fun Reading.known(): Reading.Known? = this as? Reading.Known ?: (this as? Reading.Unreadable)?.last
