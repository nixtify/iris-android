package app.iris.agent.host

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.hhmm
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.CalDavTasks
import app.iris.skills.CalendarService
import app.iris.skills.OverviewService
import app.iris.skills.TaskReadRequest
import app.iris.skills.TaskResult
import app.iris.skills.TasksChoice
import app.iris.skills.TasksOrg
import app.iris.skills.TasksOrgResult
import app.iris.skills.WeatherService
import com.anisync.android.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.json.JSONObject
import org.stypox.dicio.iris.calendar.DeviceEvent
import org.stypox.dicio.iris.chat.OverviewRequest
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent

/** What the day brings: weather, appointments, tasks, and the overview of all of it. */
internal class DayActions(private val context: Context) {
    private val weather = WeatherService(context)
    private val calendar = CalendarService(context)
    private val overview = OverviewService(context, AlarmActions(context), weather)

    val actions: Map<String, HostAction> = mapOf(
        "weather.show" to { weatherOn(it.date("date"), it.text("place")) },
        "weather.forecast" to { weatherDays(it.text("place"), it.int("days", 7)) },
        "weather.hourly" to { weatherHours(it.int("hours", 12)) },
        "calendar.show" to { appointments(it.date("date") ?: LocalDate.now(), it.int("days", 1)) },
        "calendar.next" to { nextAppointment() },
        "task.show" to { tasks(it.date("date"), it.int("days", 1)) },
        "day.overview" to { day(it.flag("tomorrow")) },
    )

    private fun question(day: LocalDate?, place: String?) = RoutedIntent(IntentKind.WEATHER, day?.let { DateSlot(it) }, place)

    private fun HostTurn.weatherOn(day: LocalDate?, place: String?): JSONObject {
        status(R.string.agent_status_weather)
        val card = weather.card(question(day, place), locale) ?: return noWeather(day, place)
        show(card)
        val range = card.range?.split(" / ")
        return success().put("place", card.city).put("date", (day ?: LocalDate.now()).toString()).put("condition", card.condition)
            .put("temperature", card.temperature).known("low", range?.getOrNull(0)).known("high", range?.getOrNull(1)).known("rain_chance", card.rainChance)
    }

    private fun HostTurn.weatherDays(place: String?, days: Int): JSONObject {
        status(R.string.agent_status_weather)
        val forecast = weather.forecast(place, days, locale) ?: return noWeather(null, place)
        show(weather.week(question(null, place), "week", locale).card)
        return success().put("place", forecast.place).put("unit", forecast.unit).put("days", forecast.days.json {
            JSONObject().put("date", it.date.toString()).put("condition", it.condition).known("low", it.low).known("high", it.high).known("rain_chance", it.rain)
        })
    }

    private fun HostTurn.weatherHours(hours: Int): JSONObject {
        status(R.string.agent_status_weather)
        // the chart needs two points; the model gets as many hours as it asked for
        val card = weather.hourly(locale, hours.coerceIn(2, 24)) ?: return noWeather(null, null)
        show(card)
        return success().put("place", card.city).put("unit", card.unit).put("hours", card.points.take(hours).json {
            JSONObject().put("time", it.hour).put("temperature", it.temperature).put("condition", it.kind.name.lowercase(Locale.ROOT)).known("rain_chance", it.rain)
        })
    }

    /** Why there is no weather, in the words of the local answer (not connected, no place, unknown city, data too old). */
    private fun HostTurn.noWeather(day: LocalDate?, place: String?): JSONObject =
        failure(if (weather.unknownPlace(place)) "not_found" else "unavailable", weather.answer(question(day, place), locale))

    private suspend fun HostTurn.appointments(day: LocalDate, days: Int): JSONObject {
        status(R.string.agent_status_calendar)
        val events = calendar.events(day, days) ?: return failure("denied")
        val agenda = calendar.agenda(RoutedIntent(IntentKind.CALENDAR_QUERY, DateSlot(day, days = days)), locale)
        if (agenda is CalendarService.Result.Agenda) show(agenda.card)
        return success().put("events", events.json { appointment(it) })
    }

    private suspend fun HostTurn.nextAppointment(): JSONObject {
        status(R.string.agent_status_calendar)
        val now = System.currentTimeMillis()
        val events = calendar.events(LocalDate.now(), LOOK_AHEAD_DAYS) ?: return failure("denied")
        return success().known("event", events.filter { it.end > now || it.allDay }.minByOrNull { it.begin }?.let { appointment(it) })
    }

    private fun HostTurn.appointment(e: DeviceEvent): JSONObject {
        // all-day events are stored at midnight UTC, timed ones in the phone's zone
        val zone = if (e.allDay) ZoneOffset.UTC else ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(e.begin).atZone(zone)
        val end = Instant.ofEpochMilli(e.end).atZone(zone)
        return JSONObject().put("date", start.toLocalDate().toString()).put("all_day", e.allDay)
            .known("start", start.toLocalTime().hhmm().takeUnless { e.allDay }).known("end", end.toLocalTime().hhmm().takeUnless { e.allDay })
            .put("title", e.title.ifBlank { string(R.string.agent_untitled) })
    }

    /** The Tasks.org app when the user chose it, otherwise the CalDAV list. */
    private suspend fun HostTurn.tasks(day: LocalDate?, days: Int): JSONObject {
        status(R.string.agent_status_tasks)
        val app = TasksOrg(context)
        if (!TasksChoice.enabled(context) || !app.installed) return serverTasks()
        return when (val read = app.read(day, days)) {
            TasksOrgResult.Missing, TasksOrgResult.Unavailable -> failure("unavailable")
            TasksOrgResult.Denied -> failure("denied")
            is TasksOrgResult.Ready -> {
                show(app.reply(read, TaskReadRequest(day, days = days), locale).card)
                success().put("tasks", read.tasks.take(MAX_TASKS).json { t ->
                    val due = t.due?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString() }
                    JSONObject().put("title", t.title).known("due", due).put("done", t.completed)
                })
            }
        }
    }

    private suspend fun serverTasks(): JSONObject {
        val server = CalDavTasks(context)
        if (!server.configured) return failure("unavailable")
        return when (val open = server.open(MAX_TASKS)) {
            // the server's list is read without due dates: the model is told what was read, no more
            is TaskResult.Ok -> success().put("tasks", open.value.json { JSONObject().put("title", it).known("due", null).put("done", false) })
            is TaskResult.Failed -> failure("failed")
        }
    }

    private suspend fun HostTurn.day(tomorrow: Boolean): JSONObject {
        status(R.string.agent_status_overview)
        val request = OverviewRequest(tomorrow)
        val said = overview.speak(request, locale)
        val glance = overview.glance(locale, request.day(LocalDate.now()))
        if (glance.weather != null || glance.events != null || glance.nextAlarm != null || glance.weatherNotice != null) show(ChatCard.Overview(glance))
        return success().put("text", said)
    }

    private companion object {
        const val LOOK_AHEAD_DAYS = 60
        const val MAX_TASKS = 30
    }
}
