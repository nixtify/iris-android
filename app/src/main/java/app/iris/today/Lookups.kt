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

/**
 * A part of the day that one of the model's own lookups knows. It is asked the same question and gives the same data, so Today and
 * Iris' answers cannot differ. A new one is added here; what shows the day does not change.
 */
internal enum class Lookup(val part: Part, val action: String) {
    LESSONS(Part.LESSONS, "school.timetable") {
        override fun entries(data: JSONObject, zone: ZoneId) = data.getJSONArray("days").objects().flatMap { day ->
            val date = LocalDate.parse(day.getString("date"))
            day.getJSONArray("lessons").objects().map { DayEntry(part, it.getString("subject"), it.time(date, zone), mark(it.getString("state")), it.getString("room")) }
        }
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
    };

    /** How many days before today still count. */
    protected open val before: Long = 0

    protected abstract fun entries(data: JSONObject, zone: ZoneId): List<DayEntry>

    /** Why it is not known, or null when that is nothing to tell the user. */
    protected open fun failed(code: HostResult.Code): Why? = when (code) {
        HostResult.Code.UNAVAILABLE -> null
        HostResult.Code.DENIED -> Why.NO_ACCESS
        else -> Why.NOT_REACHED
    }

    /** The last day that is asked about: the one after today. */
    fun last(day: LocalDate): LocalDate = day.plusDays(1)

    /** The question about [day] and the one after it. */
    fun args(day: LocalDate, locale: Locale) = HostArgs(JSONObject().put("date", "${day.minusDays(before)}").put("days", before + 2), locale)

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
