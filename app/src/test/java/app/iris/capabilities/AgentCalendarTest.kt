package app.iris.capabilities

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeCalendar
import app.iris.assistant.ChatCard
import app.iris.assistant.Conversation
import app.iris.assistant.DayAnswers
import app.iris.capabilities.calendar.CalendarNext
import app.iris.capabilities.calendar.CalendarShow
import com.anisync.android.data.AppSettings
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent

/** The appointments as data for the model and as the phone's own sentences, on a Tuesday at noon. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentCalendarTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val today = LocalDate.of(2026, 11, 10)
    private val clock = clockAt(today.atTime(12, 0))
    private val show = CalendarShow(context, clock)
    private val next = CalendarNext(context, clock)
    private val dentist = FakeCalendar.event("Zahnarzt", today, 15, 16)
    private val untitled = FakeCalendar.event("", today, 23, 24)
    private val trip = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli().let { FakeCalendar.Event("Ausflug", it, it + 86_400_000, allDay = true) }

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        Capabilities.forTests = Capabilities(setOf(show, next))
    }
    @After fun end() { Capabilities.forTests = null }

    private fun calendar(vararg events: FakeCalendar.Event, before: () -> Unit = {}) = FakeCalendar(before, *events).also { it.install(context) }
    private val answers = DayAnswers(context, Conversation(AppSettings(context)))
    private fun agenda(days: Int = 1, locale: Locale = Locale.GERMAN) = runBlocking { answers.agenda(RoutedIntent(IntentKind.CALENDAR_QUERY, DateSlot(today, days = days)), locale) }
    private fun nextOne(locale: Locale = Locale.GERMAN) = runBlocking { answers.nextAppointment(locale) }

    @Test fun appointmentsFollowTheContract() {
        calendar(trip, dentist, untitled)
        val result = show.ask()
        assertEquals("""{"ok":true,"events":[{"date":"$today","all_day":true,"start":null,"end":null,"title":"Ausflug"},""" +
            """{"date":"$today","all_day":false,"start":"15:00","end":"16:00","title":"Zahnarzt"},{"date":"$today","all_day":false,"start":"23:00","end":"00:00","title":"Ohne Titel","end_date":"${today.plusDays(1)}"}]}""", result.json().toString())
        assertEquals(ChatCard.Agenda("Dienstag, 10. November 2026", listOf(ChatCard.Agenda.Entry("Ausflug", null, true), ChatCard.Agenda.Entry("Zahnarzt", "15:00 – 16:00", false),
            ChatCard.Agenda.Entry("Ohne Titel", "23:00 – 00:00", false))), result.cards.single())
    }

    /** The day it ends is only named when it is another one; a whole day ends on itself, although Android says midnight after it. */
    @Test fun anAppointmentOverSeveralDaysSaysWhenItEnds() {
        fun ends(event: FakeCalendar.Event): String { calendar(event); return show.ask().json().getJSONArray("events").getJSONObject(0).run { "${opt("end")} ${optString("end_date", "-")}" } }
        assertEquals("16:00 -", ends(dentist))
        assertEquals("a moment", "15:00 -", ends(dentist.copy(end = dentist.begin)))
        assertEquals("14:00 ${today.plusDays(2)}", ends(FakeCalendar.event("Klassenfahrt", today, 18, 62)))
        assertEquals("null -", ends(trip))
        assertEquals("null ${today.plusDays(2)}", ends(trip.copy(end = trip.begin + 3 * 86_400_000)))
    }

    @Test fun theNextAppointmentHasNotEndedYet() {
        calendar(FakeCalendar.event("Vorbei", today, 9, 10), dentist)
        assertEquals("""{"ok":true,"event":{"date":"$today","all_day":false,"start":"15:00","end":"16:00","title":"Zahnarzt"}}""", next.said())
        assertEquals("Dein nächster Termin: Zahnarzt, Dienstag, 10. November 2026, 15:00.", nextOne().text)
        calendar(trip)
        assertEquals("Your next appointment: Ausflug, Tuesday, November 10, 2026, all day.", nextOne(Locale.ENGLISH).text)
        calendar(FakeCalendar.event("Vorbei", today, 9, 10))
        assertEquals("""{"ok":true,"event":null}""", next.said())
        assertEquals("Ich finde in den nächsten 60 Tagen keinen Termin.", nextOne().text)
    }

    /** An empty calendar, no calendar, no permission and one that does not answer are four different things, for the model and for the user. */
    @Test fun nothingPlannedIsOnlySaidWhenTheCalendarSaysSo() {
        for (question in listOf(show, next)) assertFails(HostResult.Code.DENIED, question.ask())
        assertEquals("Dafür brauche ich Zugriff auf den Kalender. Erlaube ihn unter Einstellungen, Fähigkeiten.", agenda().text)
        assertEquals(agenda().text, nextOne().text)
        calendar()
        assertEquals("""{"ok":true,"events":[]}""", show.said())
        assertEquals("Kalender für Dienstag, 10. November 2026: In deinen eingeblendeten Kalendern sind keine Termine gemeldet. Das ist keine Zusicherung, dass du Zeit hast.", agenda().text)
        calendar(dentist).visible = false
        for (question in listOf(show, next)) assertFails(HostResult.Code.UNAVAILABLE, question.ask())
        assertEquals("No readable visible calendar is available.", show.ask(locale = Locale.ENGLISH).json().getString("message"))
        assertEquals(true, "Es ist kein lesbarer, eingeblendeter Kalender vorhanden." in agenda().text)
        calendar(dentist, before = { throw IllegalStateException() })
        for (question in listOf(show, next)) assertFails(HostResult.Code.FAILED, question.ask())
        assertEquals(true, "Die Kalenderdaten konnten nicht gelesen werden." in nextOne().text)
    }

    @Test fun theAgendaIsSaidInTheLanguageOfTheQuestion() {
        calendar(trip, dentist)
        val said = agenda()
        assertEquals("Kalender für Dienstag, 10. November 2026: Ausflug (ganztägig); Zahnarzt: 15:00 – 16:00", said.text)
        assertEquals(said.text, said.spoken)
        assertEquals("Calendar for Tuesday, November 10, 2026 and the following 6 days: Ausflug (all day); Zahnarzt: 15:00 – 16:00", agenda(days = 7, Locale.ENGLISH).text)
        assertEquals("Dienstag, 10. November 2026 und den folgenden Tag", (agenda(days = 2).card as ChatCard.Agenda).title)
    }

    @Test fun aFullCalendarShowsHowMuchMoreThereIs() {
        calendar(*Array(26) { FakeCalendar.event("Termin $it", today, 10, 11) })
        val said = agenda()
        assertEquals(8 to 18, (said.card as ChatCard.Agenda).let { it.entries.size to it.more })
        assertEquals("all of them were read", false, show.ask().json().has("more"))
        assertEquals(true, said.text.endsWith("Termin 24: 10:00 – 11:00. Weitere Termine stehen in deinem Kalender."))
        calendar(*Array(27) { FakeCalendar.event("Termin $it", today, 10, 11) })
        val result = show.ask().json()
        assertEquals(26 to true, result.getJSONArray("events").length() to result.getBoolean("more"))
    }

    /** The clocks go back in this night: an appointment over it still begins and ends when the calendar says. */
    @Test fun theClockChangeMovesNothing() {
        val home = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
            val saturday = LocalDate.of(2026, 10, 24); val zone = ZoneId.of("Europe/Berlin")
            fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
            calendar(FakeCalendar.Event("Nachtdienst", at(saturday, 22), at(saturday.plusDays(1), 6)), FakeCalendar.Event("Frühstück", at(saturday.plusDays(1), 9), at(saturday.plusDays(1), 10)))
            assertEquals("""{"ok":true,"events":[{"date":"2026-10-24","all_day":false,"start":"22:00","end":"06:00","title":"Nachtdienst","end_date":"2026-10-25"},""" +
                """{"date":"2026-10-25","all_day":false,"start":"09:00","end":"10:00","title":"Frühstück"}]}""", CalendarShow(context, clockAt(saturday.atTime(12, 0))).said("days" to 2))
        } finally { TimeZone.setDefault(home) }
    }
}
