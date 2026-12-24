package app.iris.capabilities.day

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.capabilities.Capabilities
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.hhmm
import app.iris.capabilities.objects
import app.iris.capabilities.task.TaskShow
import app.iris.capabilities.weather.data
import app.iris.skills.CalendarService
import app.iris.skills.ClockFormat
import app.iris.skills.Glance
import app.iris.skills.WeatherService
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.overview.DailyOverview
import org.stypox.dicio.iris.overview.OverviewEvent
import org.stypox.dicio.iris.untis.UntisPrefs
import org.stypox.dicio.iris.weather.WeatherStore

/**
 * Today or tomorrow, part by part, each as its own capability gives it and all at the same time. A part that is not set up is left out,
 * one that could not be read is named in `missing` with its code: only an empty list means that there is nothing that day.
 */
internal class DayOverview @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capabilities: Lazy<Capabilities>,
    private val clock: Clock,
) : Capability {
    override val action = "day.overview"
    override val endsWithTurn = true
    /** More than a part may take ([PART_LIMIT]): a slow one must not cost the others. */
    override val limit = 20.seconds

    override suspend fun run(args: HostArgs): HostResult = coroutineScope {
        val today = LocalDate.now(clock)
        val day = if (args.flag("tomorrow")) today.plusDays(1) else today
        val parts = listOf(
            async { asked("lessons", "school.timetable", day, args.locale) },
            async { asked("events", "calendar.show", day, args.locale) },
            async { asked("tasks", "task.show", day, args.locale) },
        ).awaitAll().filterNotNull()
        val weather = WeatherService(context)
        val card = weather.card(RoutedIntent(IntentKind.WEATHER, DateSlot(day, Period.DAY)), args.locale)
        val data = JSONObject().put("date", "$day"); val missing = JSONObject()
        if (card != null) data.put("weather", card.data(day)) else if (WeatherStore.setUp(context)) missing.put("weather", HostResult.Code.UNAVAILABLE.id)
        for (part in parts) when {
            part.answer == null -> missing.put(part.name, part.code!!.id)
            part.name == "lessons" -> school(part.answer, day, data, missing)
            else -> {
                data.put(part.name, part.answer.getJSONArray(part.name))
                // only a calendar can have more than was read
                if (part.answer.optBoolean("more")) data.put("more_events", true)
            }
        }
        // without the permission the calendar was never set up; it is only worth a word next to something else
        if (data.length() == 1 && missing.keys().asSequence().all { it == "events" && missing.getString(it) == HostResult.Code.DENIED.id })
            return@coroutineScope HostResult.Failed(HostResult.Code.UNAVAILABLE)
        val alarms = AlarmActions(context)
        val alarm = alarms.nextAlarm()
        // a timer or reminder of Iris comes first, and what is behind it Android does not say: that is not the same as no alarm
        if (alarms.nextHidden) data.put("hidden_by_timer", true)
        else data.put("alarm", alarm?.let { JSONObject().put("date", "${it.toLocalDate()}").put("time", it.toLocalTime().hhmm()) } ?: JSONObject.NULL)
        if (missing.length() > 0) data.put("missing", missing)

        val glance = Glance(
            date = DailyOverview.dateText(day, args.locale), weather = card, events = data.optJSONArray("events")?.objects()?.map { event(it, args.locale) },
            // an alarm further ahead has nothing to do with this day
            nextAlarm = alarm?.takeIf { it.toLocalDate() == day || it.toLocalDate() == day.plusDays(1) }?.let { ClockFormat.withSuffix(context, it.toLocalTime(), args.locale) },
            weatherNotice = if (card == null) weather.notice() else null,
        )
        val shown = glance.weather != null || glance.events != null || glance.nextAlarm != null || glance.weatherNotice != null
        HostResult.Ok(data, if (shown) listOf(ChatCard.Overview(glance)) else emptyList())
    }

    private class Part(val name: String, val answer: JSONObject?, val code: HostResult.Code? = null)

    /** The lessons of [day] in the timetable's [answer], with the exams beside them, or that those could not be read. */
    private fun school(answer: JSONObject, day: LocalDate, data: JSONObject, missing: JSONObject) {
        val lessons = answer.getJSONArray("days").objects().find { it.getString("date") == "$day" }
        data.put("lessons", lessons?.getJSONArray("lessons") ?: JSONArray())
        lessons?.optJSONArray("exams")?.let { data.put("exams", it) }
        answer.optJSONObject("missing")?.optString("exams")?.takeIf { it.isNotEmpty() }?.let { missing.put("exams", it) }
    }

    /** What [action] says about [day]; null when it is not set up. */
    private suspend fun asked(name: String, action: String, day: LocalDate, locale: Locale): Part? =
        when (val result = withTimeoutOrNull(PART_LIMIT) { capabilities.get().run(action, HostArgs(JSONObject().put("date", "$day"), locale)) }) {
            null -> Part(name, null, HostResult.Code.FAILED)
            is HostResult.Ok -> Part(name, result.data)
            is HostResult.Failed -> if (result.code == HostResult.Code.UNAVAILABLE) null else Part(name, null, result.code)
        }

    private fun event(e: JSONObject, locale: Locale): OverviewEvent {
        if (e.getBoolean("all_day")) return OverviewEvent(e.getString("title"), null, true)
        fun at(day: String, time: String) = LocalDate.parse(day).atTime(LocalTime.parse(time)).atZone(clock.zone).toInstant().toEpochMilli()
        val day = e.getString("date"); val start = e.getString("start")
        return OverviewEvent(e.getString("title"), ClockFormat.withSuffix(context, LocalTime.parse(start), locale), false,
            begin = at(day, start), end = at(e.optString("end_date", day), e.getString("end")))
    }

    companion object {
        private val PART_LIMIT = 15.seconds

        /** Whether there is anything to say about a day. The alarm alone is not enough. */
        fun setUp(context: Context): Boolean =
            WeatherStore.setUp(context) || UntisPrefs.configured(context) || CalendarService(context).canRead || TaskShow.setUp(context)
    }
}
