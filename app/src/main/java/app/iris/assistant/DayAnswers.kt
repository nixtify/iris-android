package app.iris.assistant

import android.content.Context
import app.iris.capabilities.HostResult
import app.iris.capabilities.calendar.CalendarNext
import app.iris.capabilities.objects
import app.iris.skills.ClockFormat
import app.iris.skills.TaskCommands
import app.iris.skills.TaskReadRequest
import app.iris.skills.TasksChoice
import app.iris.skills.WeatherService
import app.iris.skills.localized
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.dialog.ShownList
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent

/**
 * What a day brings, in the phone's own words: appointments, tasks and the overview of everything. Made from what the capabilities read,
 * so nothing that could not be read is ever told as "nothing planned".
 */
internal class DayAnswers(private val context: Context, private val conv: Conversation) {
    private val own = OwnActions(context)
    private val weather = WeatherService(context)

    private fun Locale.text(id: Int, vararg args: Any): String = context.localized(this).getString(id, *args)
    private fun Locale.words(situation: Situation, vararg slots: Pair<String, String>): String? = PersonaDefaults.pack(if (language == "de") "de" else "en").render(situation, mapOf(*slots))
    private fun Locale.full(day: String): String = LocalDate.parse(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(this))
    private fun Locale.clock(time: String): String = ClockFormat.format(context, LocalTime.parse(time), this)

    /** The appointments asked for; they become the shown list, so that "und der zweite?" finds one. */
    suspend fun agenda(request: RoutedIntent, locale: Locale): Reply {
        val days = if (request.date?.period == Period.WEEK) 7 else (request.date?.days ?: 1).coerceIn(1, 14)
        val result = own.run("calendar.show", locale, "date" to (request.date?.date ?: LocalDate.now()).toString(), "days" to days)
        if (result !is HostResult.Ok) return noCalendar(result, locale)
        val all = result.data.getJSONArray("events").objects(); val events = all.take(READ_OUT)
        fun time(e: JSONObject) = if (e.getBoolean("all_day")) null else locale.clock(e.getString("start")) + " – " + locale.clock(e.getString("end"))
        if (events.isNotEmpty()) conv.dialog.show(ShownList("event", events.map { e ->
            Entity("event", e.getString("title"), buildMap { time(e)?.let { put("time", it) }; put("allDay", e.getBoolean("all_day").toString()) })
        }, -1))
        val details = if (events.isEmpty()) locale.text(R.string.calendar_empty)
            else events.joinToString("; ") { e -> time(e)?.let { "${e.getString("title")}: $it" } ?: locale.text(R.string.calendar_all_day, e.getString("title")) } +
                if (all.size > READ_OUT) locale.text(R.string.calendar_more) else ""
        val card = result.cards.single() as ChatCard.Agenda
        val said = locale.words(Situation.CALENDAR_AGENDA, "date" to card.title, "events" to details).orEmpty()
        return Reply(said, card = card, spoken = said, quiet = true)
    }

    suspend fun nextAppointment(locale: Locale): Reply {
        val result = own.run("calendar.next", locale)
        if (result !is HostResult.Ok) return noCalendar(result, locale)
        val e = result.data.optJSONObject("event") ?: return Reply(locale.text(R.string.calendar_next_none, CalendarNext.DAYS_AHEAD))
        val day = locale.full(e.getString("date"))
        return Reply(if (e.getBoolean("all_day")) locale.text(R.string.calendar_next_all_day, e.getString("title"), day)
            else locale.text(R.string.calendar_next, e.getString("title"), day, locale.clock(e.getString("start"))))
    }

    private fun noCalendar(result: HostResult, locale: Locale): Reply {
        val code = (result as HostResult.Failed).code
        if (code == HostResult.Code.DENIED) return Reply(locale.text(R.string.calendar_not_allowed), ok = false)
        val reason = locale.text(if (code == HostResult.Code.UNAVAILABLE) R.string.calendar_none else R.string.calendar_unreadable)
        return Reply(locale.words(Situation.ERROR, "reason" to reason) ?: reason)
    }

    /** The tasks of the Tasks app or the task server, for a sentence that named the app. */
    suspend fun tasks(text: String, locale: Locale): Reply {
        if (!TasksChoice.enabled(context)) return Reply(locale.text(R.string.tasks_org_switched_off), ok = false)
        if (TaskCommands.editsExisting(text)) return Reply(locale.text(R.string.tasks_org_edit_unsupported), ok = false)
        val request = TaskCommands.read(text) ?: TaskReadRequest(null)
        if (request.invalidDate) return Reply(locale.text(R.string.tasks_org_date_invalid), ok = false)
        val result = own.run("task.show", locale, "date" to request.day?.toString(), "days" to request.days)
        if (result is HostResult.Failed) return Reply(result.message ?: locale.text(if (result.code == HostResult.Code.DENIED) R.string.tasks_org_permission_needed else R.string.tasks_org_unavailable), ok = false)
        val titles = (result as HostResult.Ok).data.getJSONArray("tasks").objects().map { it.getString("title") }
        if (titles.isEmpty()) return Reply(locale.text(R.string.tasks_org_empty))
        val card = result.cards.singleOrNull() as ChatCard.Tasks?
        val count = titles.size + (card?.more ?: 0)
        val said = context.localized(locale).resources.getQuantityString(R.plurals.tasks_org_count, count, count) + " " + titles.take(5).joinToString(". ")
        return if (card == null) Reply(titles.joinToString("\n") { "• $it" }, spoken = said) else Reply(card.title, card = card, spoken = said, quiet = true)
    }

    /** The same panel as on the start screen, for the day asked about; the full text is what is read aloud. */
    suspend fun overview(tomorrow: Boolean, locale: Locale): Reply {
        val result = own.run("day.overview", locale, "tomorrow" to tomorrow)
        if (result is HostResult.Failed) return Reply(locale.text(if (result.code == HostResult.Code.UNAVAILABLE) R.string.day_not_set_up else R.string.day_failed), ok = false)
        val card = result.cards.singleOrNull() as ChatCard.Overview?
        val body = DayText(context, locale).of((result as HostResult.Ok).data, card?.glance?.weather?.let { weather.spoken(it, en = locale.language != "de") })
        val said = locale.words(Situation.OVERVIEW, "date" to locale.full(result.data.getString("date")), "body" to body) ?: body
        return if (card == null) Reply(said) else Reply(said, card = card, spoken = said, quiet = true)
    }

    private companion object { const val READ_OUT = 25 }
}
