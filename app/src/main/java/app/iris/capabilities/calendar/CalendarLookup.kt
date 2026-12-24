package app.iris.capabilities.calendar

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.hhmm
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.CalendarService
import app.iris.skills.ClockFormat
import app.iris.skills.localized
import com.anisync.android.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.calendar.DeviceEvent

/** A question to the calendars the user sees on this phone. No calendar at all is not the same as a day without appointments. */
internal abstract class CalendarLookup(protected val context: Context, protected val clock: Clock) : Capability {
    final override val endsWithTurn = true

    protected suspend fun read(day: LocalDate, days: Int, locale: Locale, answer: (CalendarService.Read.Events) -> HostResult): HostResult =
        when (val read = CalendarService(context).read(day, days)) {
            CalendarService.Read.Denied -> HostResult.Failed(HostResult.Code.DENIED)
            CalendarService.Read.NoCalendar -> HostResult.Failed(HostResult.Code.UNAVAILABLE, message = context.localized(locale).getString(R.string.calendar_none))
            is CalendarService.Read.Events -> answer(read)
        }

    protected fun title(e: DeviceEvent, locale: Locale): String = e.title.ifBlank { context.localized(locale).getString(R.string.agent_untitled) }

    /** Android ends a whole day at the midnight after it. */
    private fun lastDay(e: DeviceEvent, end: ZonedDateTime): LocalDate = if (e.allDay) end.minusNanos(1).toLocalDate() else end.toLocalDate()

    protected fun appointment(e: DeviceEvent, locale: Locale): JSONObject {
        // all-day events are stored at midnight UTC, timed ones in the phone's zone
        val zone = if (e.allDay) ZoneOffset.UTC else clock.zone
        val start = Instant.ofEpochMilli(e.begin).atZone(zone)
        val end = Instant.ofEpochMilli(e.end).atZone(zone)
        return JSONObject().put("date", start.toLocalDate().toString()).put("all_day", e.allDay)
            .known("start", start.toLocalTime().hhmm().takeUnless { e.allDay }).known("end", end.toLocalTime().hhmm().takeUnless { e.allDay })
            .put("title", title(e, locale))
            .apply { lastDay(e, end).let { if (it > start.toLocalDate()) put("end_date", it.toString()) } }
    }
}

/** The appointments of one or several days. */
internal class CalendarShow @Inject constructor(@ApplicationContext context: Context, clock: Clock) : CalendarLookup(context, clock) {
    override val action = "calendar.show"

    override suspend fun run(args: HostArgs): HostResult {
        val day = args.date("date") ?: LocalDate.now(clock); val days = args.int("days", 1)
        return read(day, days, args.locale) { read ->
            val data = JSONObject().put("events", read.events.json { appointment(it, args.locale) })
            if (read.more) data.put("more", true)
            HostResult.Ok(data, listOf(card(read.events, day, days, args.locale)))
        }
    }

    private fun card(events: List<DeviceEvent>, day: LocalDate, days: Int, locale: Locale): ChatCard.Agenda {
        val clockTime = ClockFormat.formatter(context, locale).withZone(clock.zone)
        val date = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        return ChatCard.Agenda(
            title = if (days == 1) date else context.localized(locale).resources.getQuantityString(R.plurals.calendar_days, days - 1, date, days - 1),
            entries = events.take(ON_CARD).map { e ->
                val time = if (e.allDay) null else clockTime.format(Instant.ofEpochMilli(e.begin)) + " – " + clockTime.format(Instant.ofEpochMilli(e.end))
                ChatCard.Agenda.Entry(title(e, locale), time, e.allDay)
            },
            more = (events.size - ON_CARD).coerceAtLeast(0),
        )
    }

    private companion object { const val ON_CARD = 8 }
}

/** The first appointment that has not ended yet. */
internal class CalendarNext @Inject constructor(@ApplicationContext context: Context, clock: Clock) : CalendarLookup(context, clock) {
    override val action = "calendar.next"

    override suspend fun run(args: HostArgs): HostResult = read(LocalDate.now(clock), DAYS_AHEAD, args.locale) { read ->
        val next = read.events.filter { it.end > clock.millis() || it.allDay }.minByOrNull { it.begin }
        HostResult.Ok(JSONObject().known("event", next?.let { appointment(it, args.locale) }))
    }

    companion object {
        /** How far it looks; the offline answer says so. */
        const val DAYS_AHEAD = 60
    }
}
