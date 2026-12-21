package app.iris.skills

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.calendar.CalendarDraft
import org.stypox.dicio.iris.calendar.CalendarStore
import org.stypox.dicio.iris.calendar.DeviceCalendar
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.RoutedIntent

/**
 * Reads and creates calendar entries through Android's calendar provider. A free day is only reported when the
 * provider really answered; an error is never turned into "nothing planned". Creating an entry always asks first
 * and is only called done after the provider returned exactly what was written.
 */
class CalendarService(private val context: Context) {
    private val store = CalendarStore(context)

    val canRead: Boolean get() = has(Manifest.permission.READ_CALENDAR)
    val canWrite: Boolean get() = has(Manifest.permission.WRITE_CALENDAR)
    private fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    sealed interface Result {
        data class Text(val text: String) : Result
        /** The agenda with a card to draw instead of the text. */
        data class Agenda(val text: String, val card: app.iris.assistant.ChatCard.Agenda, val events: List<Triple<String, String?, Boolean>> = emptyList()) : Result
        /** The text names what is missing; the permission is read access or write access. */
        data class NeedsPermission(val text: String, val write: Boolean) : Result
    }

    private fun pack(locale: Locale) = PersonaDefaults.pack(if (locale.language == "de") "de" else "en")
    private fun en(locale: Locale) = locale.language != "de"
    private fun error(locale: Locale, de: String, en: String) =
        pack(locale).render(Situation.ERROR, mapOf("reason" to if (en(locale)) en else de)) ?: if (en(locale)) en else de

    /** "When is my next appointment": the first appointment that has not ended yet, looking up to 60 days ahead. */
    suspend fun nextAppointment(locale: Locale): Result {
        if (!canRead) return Result.NeedsPermission(
            if (en(locale)) "I need calendar access for that. Allow it in Settings, Skills." else "Dafür brauche ich Zugriff auf den Kalender. Erlaube ihn unter Einstellungen, Fähigkeiten.", write = false,
        )
        return try {
            val calendars = withContext(Dispatchers.IO) { store.calendars() }
            if (calendars.isEmpty()) return Result.Text(error(locale, "Es ist kein lesbarer, eingeblendeter Kalender vorhanden.", "No readable visible calendar is available."))
            val now = System.currentTimeMillis()
            val next = withContext(Dispatchers.IO) { store.events(LocalDate.now(), 60, calendars) }.filter { it.end > now || it.allDay }.minByOrNull { it.begin }
            val e = en(locale)
            if (next == null) return Result.Text(if (e) "I find no appointment in the next 60 days." else "Ich finde in den nächsten 60 Tagen keinen Termin.")
            val zone = ZoneId.systemDefault()
            val start = Instant.ofEpochMilli(next.begin).atZone(zone)
            val day = start.toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
            val title = next.title.ifBlank { if (e) "Untitled" else "Ohne Titel" }
            val time = if (next.allDay) (if (e) "all day" else "ganztägig") else ClockFormat.formatter(context, locale).format(start)
            Result.Text(if (e) "Your next appointment: $title, $day, $time." else "Dein nächster Termin: $title, $day, $time.")
        } catch (_: Exception) {
            Result.Text(error(locale, "Die Kalenderdaten konnten nicht gelesen werden.", "Calendar data could not be read."))
        }
    }

    suspend fun agenda(request: RoutedIntent, locale: Locale): Result {
        if (!canRead) return Result.NeedsPermission(
            if (en(locale)) "I need calendar access for that. Allow it in Settings, Skills." else "Dafür brauche ich Zugriff auf den Kalender. Erlaube ihn unter Einstellungen, Fähigkeiten.",
            write = false,
        )
        return try {
            val day = request.date?.date ?: LocalDate.now()
            val days = if (request.date?.period == Period.WEEK) 7 else (request.date?.days ?: 1).coerceIn(1, 14)
            val calendars = withContext(Dispatchers.IO) { store.calendars() }
            if (calendars.isEmpty()) return Result.Text(error(locale, "Es ist kein lesbarer, eingeblendeter Kalender vorhanden.", "No readable visible calendar is available."))
            val events = withContext(Dispatchers.IO) { store.events(day, days, calendars) }
            val e = en(locale)
            val date = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)) +
                if (days > 1) (if (e) " and the following ${days - 1} day${if (days == 2) "" else "s"}" else " und die folgenden ${days - 1} Tage") else ""
            val zone = ZoneId.systemDefault()
            val fmt = ClockFormat.formatter(context, locale)
            val details = if (events.isEmpty()) {
                if (e) "No appointments are reported in your visible calendars. This does not guarantee availability."
                else "In deinen eingeblendeten Kalendern sind keine Termine gemeldet. Das ist keine Zusicherung, dass du Zeit hast."
            } else events.take(25).joinToString("; ") { ev ->
                val title = ev.title.ifBlank { if (e) "Untitled" else "Ohne Titel" }
                if (ev.allDay) "$title (${if (e) "all day" else "ganztägig"})"
                else "$title: ${Instant.ofEpochMilli(ev.begin).atZone(zone).format(fmt)} – ${Instant.ofEpochMilli(ev.end).atZone(zone).format(fmt)}"
            } + if (events.size > 25) (if (e) ". More appointments are in your calendar." else ". Weitere Termine stehen in deinem Kalender.") else ""
            val text = pack(locale).render(Situation.CALENDAR_AGENDA, mapOf("date" to date, "events" to details)).orEmpty()
            val short = ClockFormat.formatter(context, locale)
            val card = app.iris.assistant.ChatCard.Agenda(
                title = date,
                entries = events.take(8).map { ev ->
                    app.iris.assistant.ChatCard.Agenda.Entry(
                        ev.title.ifBlank { if (e) "Untitled" else "Ohne Titel" },
                        if (ev.allDay) null else Instant.ofEpochMilli(ev.begin).atZone(zone).format(short) + " – " + Instant.ofEpochMilli(ev.end).atZone(zone).format(short),
                        ev.allDay,
                    )
                },
                more = (events.size - 8).coerceAtLeast(0),
            )
            Result.Agenda(text, card, events.take(25).map { ev -> Triple(ev.title.ifBlank { if (e) "Untitled" else "Ohne Titel" }, if (ev.allDay) null else Instant.ofEpochMilli(ev.begin).atZone(zone).format(short) + " – " + Instant.ofEpochMilli(ev.end).atZone(zone).format(short), ev.allDay) })
        } catch (_: Exception) {
            Result.Text(error(locale, "Die Kalenderdaten konnten nicht gelesen werden. Bitte Zugriff und Kalenderanbieter prüfen.", "Calendar data could not be read. Please check access and the calendar provider."))
        }
    }

    /**
     * The appointments from [day] on for [days] days, for the assistant's model: null without read access, an empty list when the
     * visible calendars report none. All-day events keep their day (stored in UTC by Android).
     */
    suspend fun events(day: LocalDate, days: Int): List<org.stypox.dicio.iris.calendar.DeviceEvent>? {
        if (!canRead) return null
        return withContext(Dispatchers.IO) { store.calendars().takeIf { it.isNotEmpty() }?.let { store.events(day, days.coerceIn(1, 31), it) }.orEmpty() }
            .sortedBy { it.begin }
    }

    suspend fun writableCalendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) { store.calendars().filter { it.writable } }

    /** Writes [draft] and says so only if the provider returned exactly what was written. */
    suspend fun create(draft: CalendarDraft, calendar: DeviceCalendar, start: Instant): Boolean =
        try { withContext(Dispatchers.IO) { store.insert(draft, calendar, start) } } catch (_: Exception) { false }
}
