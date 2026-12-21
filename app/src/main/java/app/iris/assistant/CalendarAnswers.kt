package app.iris.assistant

import app.iris.log.IrisLog
import app.iris.skills.CalendarService
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import org.stypox.dicio.iris.agent.Situation
import org.stypox.dicio.iris.alarm.AlarmPlan
import org.stypox.dicio.iris.calendar.CalendarDraft
import org.stypox.dicio.iris.calendar.DeviceCalendar
import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.dialog.PickTalk
import org.stypox.dicio.iris.dialog.ShownList
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.TimeExtractor

/**
 * The calendar in conversation: an agenda that was asked for (kept as a shown list for follow-ups), and a new appointment
 * built over several turns (date, time, title, which calendar), saved only after the user's yes and verified afterwards.
 */
internal class CalendarAnswers(private val calendar: CalendarService, private val conv: Conversation) {

    /** An agenda answer; its events become the shown list, with [focus] on the one meant (-1: none). */
    fun agendaReply(r: CalendarService.Result, focus: Int): Reply = when (r) {
        is CalendarService.Result.Text -> Reply(r.text)
        is CalendarService.Result.Agenda -> {
            if (r.events.isNotEmpty()) conv.dialog.show(ShownList("event", r.events.map { (title, time, allDay) -> Entity("event", title, buildMap { time?.let { put("time", it) }; put("allDay", allDay.toString()) }) }, focus))
            Reply(r.text, card = r.card, spoken = r.text, quiet = true)
        }
        is CalendarService.Result.NeedsPermission -> Reply(r.text, ok = false)
    }

    /** The next step of a new appointment: ask for what is missing, the calendar, or the confirmation. */
    suspend fun advance(draft: CalendarDraft, locale: Locale, say: Say): Reply {
        val en = locale.language != "de"
        if (draft.invalid) return Reply(
            if (en) "The date, time or duration is not clearly valid. The appointment was not saved."
            else "Datum, Uhrzeit oder Dauer sind nicht eindeutig gültig. Der Termin wurde nicht gespeichert.", ok = false,
        )
        val missing = when {
            draft.date == null -> Situation.CALENDAR_ASK_DATE
            draft.time == null -> Situation.ASK_TIME
            draft.title == null -> Situation.CALENDAR_ASK_TITLE
            else -> null
        }
        if (missing != null) { conv.pending = Pending.Draft(draft); return Reply(say(missing, emptyMap())) }

        if (!calendar.canWrite) return Reply(
            if (en) "I need permission to write to your calendar. Allow it in Settings, Skills."
            else "Ich brauche die Erlaubnis, in deinen Kalender zu schreiben. Erlaube sie unter Einstellungen, Fähigkeiten.", ok = false,
        )
        val zone = ZoneId.systemDefault()
        val start = AlarmPlan.resolve(draft.date!!, draft.time!!, ZonedDateTime.now(zone))
            ?: return Reply(
                if (en) "That start time is in the past or unclear because of a clock change."
                else "Diese Startzeit liegt in der Vergangenheit oder ist durch die Zeitumstellung nicht eindeutig.", ok = false,
            )
        val calendars = try { calendar.writableCalendars() } catch (_: Exception) {
            return Reply(if (en) "Calendars could not be read." else "Die Kalender konnten nicht gelesen werden.", ok = false)
        }
        if (calendars.isEmpty()) return Reply(
            if (en) "There is no writable visible calendar." else "Es ist kein beschreibbarer, eingeblendeter Kalender vorhanden.", ok = false,
        )
        if (calendars.size == 1) return confirmation(draft, calendars.single(), start, zone, locale, say)
        conv.pending = Pending.Choose(draft, calendars, start)
        return Reply(say(Situation.CALENDAR_CHOOSE, mapOf("choices" to calendars.mapIndexed { i, c -> "${i + 1}: ${c.name}" }.joinToString(". "))))
    }

    /** The answer to "for which day / at what time / what title?"; null when it does not fit the question. */
    suspend fun answerDraft(d: CalendarDraft, input: String, locale: Locale, say: Say): Reply? {
        val n = Normalizer.normalize(input)
        val parsed = CalendarDraft.parse(input, LocalDate.now())
        val updated = when {
            d.date == null -> DateExtractor.extract(n, LocalDate.now()).takeUnless { it.invalid }?.slot?.date
                ?.let { d.copy(date = it, time = d.time ?: parsed.time, title = d.title ?: parsed.title) }
            d.time == null -> TimeExtractor.extract(n).takeUnless { it.invalid || it.ambiguous }?.time
                ?.let { d.copy(time = it, title = d.title ?: parsed.title) }
            else -> (parsed.title ?: input.trim()).takeIf { it.isNotBlank() && it.length <= 120 }?.let { d.copy(title = it) }
        }
        return updated?.let { advance(it, locale, say) }
    }

    /** The calendar picked from the offered ones; null when the answer names none of them. */
    fun pickCalendar(open: Pending.Choose, input: String, locale: Locale, say: Say): Reply? =
        PickTalk.pick(input, open.calendars.map { Entity("calendar", it.name) })
            ?.let { confirmation(open.draft, open.calendars[it], open.start, ZoneId.systemDefault(), locale, say) }

    private fun confirmation(draft: CalendarDraft, cal: DeviceCalendar, start: Instant, zone: ZoneId, locale: Locale, say: Say): Reply {
        conv.pending = Pending.Confirm(draft, cal, start, zone)
        val date = draft.date!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        val end = start.plusSeconds(draft.minutes * 60).atZone(zone).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale))
        return Reply(say(Situation.CALENDAR_CONFIRM, mapOf("title" to draft.title!!, "date" to date, "time" to draft.time.toString(), "end" to end, "calendar" to cal.name)))
    }

    /** The yes to the confirmation: saved only if the start is still valid, and reported as Android verified it. */
    suspend fun save(c: Pending.Confirm, locale: Locale, say: Say): Reply {
        val en = locale.language != "de"
        if (ZoneId.systemDefault() != c.zone || !c.start.isAfter(Instant.now())) return Reply(
            if (en) "The start time changed or has passed. Please ask again." else "Die Startzeit hat sich geändert oder ist vergangen. Bitte frage noch einmal.", ok = false,
        )
        val saved = calendar.create(c.draft, c.calendar, c.start)
        IrisLog.d("Assistant", "calendar create verified=$saved")
        val date = c.draft.date!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        return if (saved) Reply(say(Situation.CALENDAR_CREATED, mapOf("title" to c.draft.title!!, "date" to date, "time" to c.draft.time.toString(), "calendar" to c.calendar.name)))
        else Reply(say(Situation.CALENDAR_UNCONFIRMED, mapOf("title" to c.draft.title!!)), ok = false)
    }
}
