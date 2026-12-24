package app.iris.capabilities

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.ChatCard
import app.iris.assistant.Conversation
import app.iris.assistant.DayAnswers
import app.iris.capabilities.HostResult.Code
import app.iris.capabilities.day.DayOverview
import app.iris.skills.WeatherService
import com.anisync.android.data.AppSettings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Collections
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.weather.WeatherStore

/** The overview puts together what the parts say: here invented school, calendar and task answers, on a Tuesday. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentDayOverviewTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()
    private val asked = Collections.synchronizedList(mutableListOf<String>())

    private val math = """{"start":"08:00","end":"08:45","subject":"Mathematik","room":"R1","teacher":"MUS","state":"regular"}"""
    private val german = """{"start":"08:50","end":"09:35","subject":"Deutsch","room":"R1","teacher":"MUS","state":"cancelled"}"""
    private val dentist = """{"date":"$today","all_day":false,"start":"15:00","end":"16:00","title":"Zahnarzt"}"""
    private val rubbish = """{"title":"Müll","due":"$today","done":false}"""

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        alarm(null)
    }
    @After fun end() { Capabilities.forTests = null; WeatherStore.prefs(context).edit().clear().commit() }

    private fun ok(data: String) = HostResult.Ok(JSONObject(data))
    private fun no(code: Code) = HostResult.Failed(code)
    private fun lessons(vararg of: String) = ok("""{"days":[{"date":"$today","lessons":[${of.joinToString(",")}]}]}""")

    /** The overview of a phone whose parts answer like this; a part that is not named is not set up. */
    private fun overview(school: HostResult = no(Code.UNAVAILABLE), calendar: HostResult = no(Code.UNAVAILABLE), tasks: HostResult = no(Code.UNAVAILABLE)): DayOverview {
        lateinit var all: Capabilities
        val parts = mapOf("school.timetable" to school, "calendar.show" to calendar, "task.show" to tasks)
            .map { (action, result) -> ExampleCapability(action, endsWithTurn = true) { asked += "$action ${it.date("date")}"; result } }
        val overview = DayOverview(context, { all }, java.time.Clock.system(zone))
        all = Capabilities(parts.toSet() + overview)
        Capabilities.forTests = all
        return overview
    }
    private fun answer(tomorrow: Boolean = false, locale: Locale = Locale.GERMAN) = runBlocking { DayAnswers(context, Conversation(AppSettings(context))).overview(tomorrow, locale) }

    private fun alarm(at: LocalDateTime?, own: Boolean = false) {
        val manager = context.getSystemService(AlarmManager::class.java)
        // null: the clock app that set it says no more about itself
        val from = if (own) PendingIntent.getActivity(context, 1, Intent("alarm"), PendingIntent.FLAG_IMMUTABLE) else null
        manager.cancel(ring)
        if (at != null) manager.setAlarmClock(AlarmManager.AlarmClockInfo(at.atZone(zone).toInstant().toEpochMilli(), from), ring)
    }
    private val ring by lazy { PendingIntent.getBroadcast(context, 2, Intent("ring"), PendingIntent.FLAG_IMMUTABLE) }

    private fun weather(received: Long = System.currentTimeMillis() / 1000) {
        WeatherStore.setEnabled(context, true)
        WeatherStore.prefs(context).edit().putString("payload", JSONArray().put(JSONObject().put("location", "Musterstadt").put("timestamp", received)
            .put("currentTemp", 278.15).put("currentConditionCode", 800).put("sunRise", today.atTime(7, 0).atZone(zone).toEpochSecond())
            .put("todayMinTemp", 273.15).put("todayMaxTemp", 279.15).put("forecasts", JSONArray())).toString()).commit()
    }

    @Test fun everyPartComesInTheShapeOfItsOwnAction() {
        weather(); alarm(today.plusDays(2).atTime(6, 30))
        val result = overview(lessons(math, german), ok("""{"events":[$dentist]}"""), ok("""{"tasks":[$rubbish]}""")).ask()
        val data = result.json()
        assertEquals("""{"place":"Musterstadt","date":"$today","condition":"Klar","temperature":"6°","low":"0°","high":"6°","rain_chance":null}""", data.getJSONObject("weather").toString())
        data.remove("weather")
        assertEquals("""{"ok":true,"date":"$today","lessons":[$math,$german],"events":[$dentist],"tasks":[$rubbish],"alarm":{"date":"${today.plusDays(2)}","time":"06:30"}}""", data.toString())
        assertEquals(setOf("school.timetable $today", "calendar.show $today", "task.show $today"), asked.toSet())
        val glance = (result.cards.single() as ChatCard.Overview).glance
        assertEquals(listOf("Zahnarzt" to "15:00 Uhr"), glance.events!!.map { it.title to it.timeText })
        assertEquals("an alarm of another day is not on the card of this one", null, glance.nextAlarm)
    }

    @Test fun anEventOnTheCardKeepsItsBeginningAndItsEnd() {
        fun of(event: String) = (overview(calendar = ok("""{"events":[$event]}""")).ask().cards.single() as ChatCard.Overview).glance.events!!.single()
        fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(at(today, 15) to at(today, 16), of(dentist).let { it.begin to it.end })
        assertEquals("a moment is no whole day", at(today, 15) to at(today, 15), of(dentist.replace("16:00", "15:00")).let { it.begin to it.end })
        assertEquals(at(today, 15) to at(today.plusDays(2), 16), of(dentist.replace("}", ""","end_date":"${today.plusDays(2)}"}""")).let { it.begin to it.end })
    }

    @Test fun aCalendarWithMoreThanWasReadSaysSo() {
        assertEquals("""{"ok":true,"date":"$today","events":[$dentist],"more_events":true,"alarm":null}""", overview(calendar = ok("""{"events":[$dentist],"more":true}""")).ask().json().toString())
    }

    @Test fun tomorrowIsAskedOfEveryPart() {
        alarm(today.plusDays(1).atTime(6, 30))
        val result = overview(ok("""{"days":[]}"""), ok("""{"events":[]}""")).ask("tomorrow" to true)
        assertEquals("""{"ok":true,"date":"${today.plusDays(1)}","lessons":[],"events":[],"alarm":{"date":"${today.plusDays(1)}","time":"06:30"}}""", result.json().toString())
        assertTrue("$asked", asked.all { it.endsWith("${today.plusDays(1)}") })
        assertEquals("06:30 Uhr", (result.cards.single() as ChatCard.Overview).glance.nextAlarm)
    }

    /** Only what is set up counts. What could not be read is named, so that nobody takes it for a free day. */
    @Test fun aPartThatCouldNotBeReadIsMissingAndNotEmpty() {
        weather(received = 1000); alarm(today.plusDays(1).atTime(6, 30), own = true)
        val data = overview(no(Code.FAILED), no(Code.DENIED), ok("""{"tasks":[]}""")).ask().json()
        assertEquals(mapOf("weather" to "unavailable", "lessons" to "failed", "events" to "denied"), data.getJSONObject("missing").let { m -> m.keys().asSequence().associateWith(m::getString) })
        data.remove("missing")
        assertEquals("an alarm behind a timer of Iris is not \"no alarm\"", """{"ok":true,"date":"$today","tasks":[],"hidden_by_timer":true}""", data.toString())
        assertEquals("Übersicht für ${day()}. Es ist keine Aufgabe fällig. Nicht verfügbar: Schule, Kalender, Wecker, Wetter.", answer().text)
    }

    /** An exam nobody can see in the lessons, and exams that could not be read, are said with and without the model. */
    @Test fun examsBesideTheLessonsAreNotLost() {
        val trip = """{"start":"08:00","end":"13:00","subject":"Ausflug","room":"","teacher":"","state":"irregular","replaces":[{"subject":"Deutsch","state":"cancelled"},{"subject":"Kunst","state":"regular"}]}"""
        val exam = """"exams":[{"subject":"Mathematik","kind":"Klausur 1","room":""}]"""
        fun school(more: String, missing: String = "") = overview(ok("""{"days":[{"date":"$today","lessons":[$trip]$more}]$missing}"""))
        assertEquals("""{"ok":true,"date":"$today","lessons":[$trip],$exam,"alarm":null}""", school(",$exam").ask().json().toString())
        assertEquals("Übersicht für ${day()}. Schule von 08:00 Uhr bis 13:00 Uhr: Ausflug. Es entfällt: Deutsch. Klausur ohne Uhrzeit: Mathematik. Android meldet keinen nächsten Wecker.", answer().text)
        assertEquals("""{"exams":"failed"}""", school("", ""","missing":{"exams":"failed"}""").ask().json().getJSONObject("missing").toString())
        assertTrue(answer().text, answer().text.endsWith("Nicht verfügbar: Klausuren."))
        school("", ""","missing":{"exams":"denied"}""")
        assertTrue("a school that never shares them is not worth a word every day", "Klausuren" !in answer().text)
    }

    @Test fun withoutAnyPartThereIsNoOverview() {
        alarm(today.plusDays(1).atTime(6, 30))
        assertFails(Code.UNAVAILABLE, overview().ask())
        assertFails(Code.UNAVAILABLE, overview(calendar = no(Code.DENIED)).ask())
        assertEquals(false, answer().ok)
        assertEquals("a school that does not answer is set up", """{"lessons":"failed"}""", overview(no(Code.FAILED)).ask().json().getJSONObject("missing").toString())
    }

    @Test fun thePhoneSaysTheSameWithoutTheModel() {
        alarm(today.plusDays(2).atTime(6, 30))
        overview(lessons(math, german), ok("""{"events":[{"date":"$today","all_day":true,"start":null,"end":null,"title":"Ausflug"},$dentist]}"""), ok("""{"tasks":[$rubbish]}"""))
        val said = answer()
        val ringsOn = today.plusDays(2).format(java.time.format.DateTimeFormatter.ofPattern("EEEE", Locale.GERMAN))
        assertEquals("Übersicht für ${day()}. Schule von 08:00 Uhr bis 08:45 Uhr: Mathematik. Es entfällt: Deutsch. Termine: Ausflug (ganztägig); Zahnarzt um 15:00 Uhr. Fällig: Müll. Nächster Wecker: $ringsOn, 06:30 Uhr.", said.text)
        assertEquals(said.text, said.spoken)
        assertTrue(said.card is ChatCard.Overview)
        assertTrue(answer(locale = Locale.ENGLISH).text.contains("School from 08:00 to 08:45: Mathematik. Cancelled: Deutsch. Appointments: Ausflug (all day); Zahnarzt at 15:00. Due: Müll."))
    }

    @Test fun thePhoneOffersItAsSoonAsOnePartIsSetUp() {
        assertEquals(false, DayOverview.setUp(context))
        WeatherService(context).setEnabled(true)
        assertEquals("switched on, but nothing was sent yet", false, DayOverview.setUp(context))
        weather()
        assertEquals(true, DayOverview.setUp(context))
    }

    private fun day() = today.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).withLocale(Locale.GERMAN))
}
