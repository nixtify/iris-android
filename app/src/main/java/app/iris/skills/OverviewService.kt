package app.iris.skills

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.calendar.CalendarStore
import org.stypox.dicio.iris.chat.OverviewRequest
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.overview.DailyOverview
import org.stypox.dicio.iris.overview.OverviewEvent
import org.stypox.dicio.iris.overview.Source

/**
 * The daily overview: appointments, next alarm and weather for today or tomorrow, read once when asked. Each source
 * is real data or an honest "not available"; a source that cannot be read is never reported as empty.
 */
/** Today at a glance for the card at the top of Home: weather card, appointments, next alarm. Each part may be missing. */
data class Glance(
    val date: String,
    val weather: app.iris.assistant.ChatCard.Weather?,
    /** null when the calendar cannot be read; empty when there is simply nothing today. */
    val events: List<OverviewEvent>?,
    val nextAlarm: String?,
    /** Why there is no weather although the connection is on (stale, no place, nothing received); null when fine or switched off. */
    val weatherNotice: WeatherService.Notice? = null,
    val hourly: app.iris.assistant.ChatCard.WeatherHourly? = null,
)

class OverviewService(
    private val context: Context,
    private val alarms: AlarmActions,
    private val weather: WeatherService,
) {
    suspend fun speak(request: OverviewRequest, locale: Locale): String {
        val en = locale.language != "de"
        val day = request.day(LocalDate.now())
        val body = DailyOverview.compose(
            en = en,
            events = events(day, en, locale),
            nextAlarm = try { if (alarms.nextHidden) Source.Unavailable() else Source.Data(alarms.nextAlarm()) } catch (_: Exception) { Source.Unavailable() },
            weather = weather(day, locale),
            notifications = null,
            locale = locale,
        )
        val slots = mapOf("date" to DailyOverview.dateText(day, locale), "body" to body)
        return PersonaDefaults.pack(if (en) "en" else "de").render(Situation.OVERVIEW, slots) ?: body
    }

    suspend fun glance(locale: Locale, day: LocalDate = LocalDate.now()): Glance {
        val en = locale.language != "de"
        val today = day
        val events = (events(today, en, locale) as? Source.Data)?.value
        val alarm = try { alarms.nextAlarm() } catch (_: Exception) { null }
        val alarmText = alarm?.takeIf { it.toLocalDate() == today || it.toLocalDate() == today.plusDays(1) }?.let {
            ClockFormat.withSuffix(context, it.toLocalTime(), locale)
        }
        val card = try { if (day == LocalDate.now()) weather.today(locale) else weather.card(RoutedIntent(IntentKind.WEATHER, DateSlot(day, Period.DAY)), locale) } catch (_: Exception) { null }
        return Glance(DailyOverview.dateText(today, locale), card, events, alarmText, if (card == null) weather.notice() else null)
    }

    private suspend fun events(day: LocalDate, en: Boolean, locale: Locale): Source<List<OverviewEvent>> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return Source.Unavailable(if (en) "calendar access is not allowed" else "Kalenderzugriff ist nicht erlaubt")
        }
        return try {
            withContext(Dispatchers.IO) {
                val store = CalendarStore(context)
                val calendars = store.calendars()
                if (calendars.isEmpty()) Source.Unavailable(if (en) "no readable calendar" else "kein lesbarer Kalender")
                else {
                    val fmt = ClockFormat.formatter(context, locale)
                    Source.Data(store.events(day, 1, calendars).map { e ->
                        OverviewEvent(
                            e.title,
                            if (e.allDay) null else Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()).format(fmt) + (if (!en && ClockFormat.is24(context, locale)) " Uhr" else ""),
                            e.allDay,
                            begin = e.begin,
                            end = e.end,
                        )
                    })
                }
            }
        } catch (_: Exception) { Source.Unavailable() }
    }

    private fun weather(day: LocalDate, locale: Locale): Source<String> = try {
        weather.forecastText(RoutedIntent(IntentKind.WEATHER, DateSlot(day, Period.DAY)), locale)?.let { Source.Data(it) } ?: Source.Unavailable()
    } catch (_: Exception) { Source.Unavailable() }
}
