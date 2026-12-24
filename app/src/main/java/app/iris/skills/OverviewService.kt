package app.iris.skills

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CancellationException
import org.stypox.dicio.iris.classic.AlarmActions
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.overview.DailyOverview
import org.stypox.dicio.iris.overview.OverviewEvent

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

/** Reads the [Glance] of Home. A source that cannot be read is never reported as empty. */
class OverviewService(
    private val context: Context,
    private val alarms: AlarmActions,
    private val weather: WeatherService,
) {
    suspend fun glance(locale: Locale, day: LocalDate = LocalDate.now()): Glance {
        val today = day
        val events = events(today, locale)
        val alarm = try { alarms.nextAlarm() } catch (_: Exception) { null }
        val alarmText = alarm?.takeIf { it.toLocalDate() == today || it.toLocalDate() == today.plusDays(1) }?.let {
            ClockFormat.withSuffix(context, it.toLocalTime(), locale)
        }
        val card = try { if (day == LocalDate.now()) weather.today(locale) else weather.card(RoutedIntent(IntentKind.WEATHER, DateSlot(day, Period.DAY)), locale) } catch (_: Exception) { null }
        return Glance(DailyOverview.dateText(today, locale), card, events, alarmText, if (card == null) weather.notice() else null)
    }

    private suspend fun events(day: LocalDate, locale: Locale): List<OverviewEvent>? {
        val read = try { CalendarService(context).read(day, 1) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        return (read as? CalendarService.Read.Events)?.events?.map { e ->
            OverviewEvent(e.title, if (e.allDay) null else ClockFormat.withSuffix(context, Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()).toLocalTime(), locale), e.allDay, begin = e.begin, end = e.end)
        }
    }
}
