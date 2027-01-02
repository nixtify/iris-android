package app.iris.today

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.TestKeystore
import app.iris.agent.host.FakeCalendar
import app.iris.agent.host.FakeCalendar.Companion.event
import app.iris.agent.host.FakeSchool
import app.iris.capabilities.Capabilities
import app.iris.capabilities.HostArgs
import app.iris.capabilities.calendar.CalendarShow
import app.iris.capabilities.clockAt
import app.iris.capabilities.day.DayOverview
import app.iris.capabilities.objects
import app.iris.capabilities.school.SchoolHomework
import app.iris.capabilities.school.SchoolTimetable
import app.iris.capabilities.task.TaskShow
import app.iris.skills.CalDavTasks
import app.iris.today.Reading.Why
import java.time.LocalDate
import java.time.ZoneId
import java.util.Collections
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Today and the overview Iris answers with, over the same real lookups and invented servers, on a Tuesday at seven. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TodayAndOverviewTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val day = LocalDate.of(2026, 11, 10)
    private val clock = clockAt(day.atTime(7, 0))
    private val school = FakeSchool(context)
    private val taskServer = Collections.synchronizedList(mutableListOf<String>())
    private var taskCode = 207
    private val work = CoroutineScope(Dispatchers.Default)

    private lateinit var overview: DayOverview
    private val capabilities by lazy {
        overview = DayOverview(context, { all }, clock)
        Capabilities(setOf(SchoolTimetable(school.untis, clock), SchoolHomework(school.untis, clock), CalendarShow(context, clock), TaskShow(context), overview))
    }
    private val all: Capabilities get() = capabilities

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        TestKeystore.install()
        CalDavTasks.clientForTests = OkHttpClient.Builder().addInterceptor { chain ->
            taskServer += chain.request().method
            val body = """<d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:response><c:calendar-data>BEGIN:VCALENDAR
BEGIN:VTODO
SUMMARY:Buch abgeben
DUE;VALUE=DATE:20261110
END:VTODO
END:VCALENDAR</c:calendar-data></d:response></d:multistatus>"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(taskCode).message("").body(body.toResponseBody()).build()
        }.build()
    }

    @After fun end() { work.cancel(); school.signOut(); CalDavTasks(context).clear(); CalDavTasks.clientForTests = null }

    private fun setUp() {
        school.signIn()
        school.lessons(school.lesson(day, 800, 845, "Mathe"), school.lesson(day, 850, 935, "Deutsch", "code" to "cancelled"), school.lesson(day.plusDays(1), 800, 845, "Kunst"))
        school.answers["api/homeworks/lessons"] = """{"data":{"lessons":[{"id":7,"subject":"Deutsch"}],"homeworks":[{"lessonId":7,"dueDate":${school.number(day.plusDays(1))},"text":"Gedicht lernen","completed":false}]}}"""
        FakeCalendar(events = arrayOf(event("Zahnarzt", day, 15, 16))).install(context)
        CalDavTasks(context).save("https://aufgaben.example.org/liste", "max.muster", "example-password")
    }

    /** What stands there once every part has been read. */
    private fun today(): Today = runBlocking {
        val reader = TodayReader({ capabilities }, AndroidDayPhone(context), clock, work, { Locale.GERMAN })
        val looking = launch(Dispatchers.Default) { reader.follow() }
        withTimeout(20_000) { reader.today.first { today -> Part.entries.none { today[it] == Reading.Loading } } }.also { looking.cancel() }
    }

    private fun overview(): JSONObject = runBlocking { capabilities.run("day.overview", HostArgs(JSONObject(), Locale.GERMAN)) }.json()
    private fun JSONObject.titles(part: String, name: String) = getJSONArray(part).objects().map { it.getString(name) }
    private fun homework(): JSONObject = runBlocking { capabilities.run("school.homework", HostArgs(JSONObject(), Locale.GERMAN)) }.json()
    private fun Today.titles(part: Part) = this[part].entries.filter { it.day(ZoneId.systemDefault()) == day }.map { it.title }

    @Test fun bothSayTheSame() {
        setUp()
        val today = today(); val said = overview()
        assertEquals(listOf("Mathe", "Deutsch"), today.titles(Part.LESSONS))
        assertEquals(said.titles("lessons", "subject"), today.titles(Part.LESSONS))
        assertEquals(said.getJSONArray("lessons").objects().map { it.getString("state") == "cancelled" }, today[Part.LESSONS].entries.take(2).map { it.mark == Mark.CANCELLED })
        assertEquals(listOf("Zahnarzt"), today.titles(Part.EVENTS))
        assertEquals(said.titles("events", "title"), today.titles(Part.EVENTS))
        assertEquals(listOf("Buch abgeben"), today.titles(Part.TASKS))
        assertEquals(said.titles("tasks", "title"), today.titles(Part.TASKS))
        assertEquals("one login for the timetable, one for the homework, one for the overview", 3, school.asked.count { it == "authenticate" })
    }

    @Test fun theHomeworkIsWhatIrisAnswersWith() {
        setUp()
        val today = today(); val said = homework().getJSONArray("homework").objects().single()
        val entry = today[Part.HOMEWORK].entries.single()
        assertEquals("${said.getString("subject")}: ${said.getString("text")}", entry.title)
        assertEquals("Deutsch: Gedicht lernen", entry.title)
        assertEquals(Time.On(LocalDate.parse(said.getString("due"))), entry.time)
        assertEquals(day.plusDays(1), today.nextSchoolDay(day, ZoneId.systemDefault()))
    }

    @Test fun bothNameWhatCouldNotBeRead() {
        setUp(); taskCode = 401; school.answers["authenticate"] = """{"error":{"code":-8504}}"""
        val today = today()
        assertEquals(Why.NO_ACCESS, (today[Part.LESSONS] as Reading.Unreadable).why)
        assertEquals(Why.NO_ACCESS, (today[Part.HOMEWORK] as Reading.Unreadable).why)
        assertEquals(Why.NO_ACCESS, (today[Part.TASKS] as Reading.Unreadable).why)
        assertEquals(setOf("lessons", "tasks"), overview().getJSONObject("missing").keys().asSequence().toSet())
        val school = school.asked.size; val tasks = taskServer.size
        today()
        assertEquals("a refused login is not tried again by itself", school to tasks, this.school.asked.size to taskServer.size)
    }

    @Test fun bothSayThatATimerHidesTheAlarm() {
        val own = PendingIntent.getActivity(context, 0, Intent("example"), PendingIntent.FLAG_IMMUTABLE)
        context.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 600_000, own), own)
        setUp()
        assertEquals(Reading.Unreadable(Why.BEHIND_TIMER), today()[Part.ALARM])
        assertTrue(overview().getBoolean("hidden_by_timer"))
    }

    @Test fun aSchoolWithoutHomeworkIsNotOutOfReach() {
        setUp(); school.codes["api/homeworks/lessons"] = 404
        val today = today()
        assertEquals(Reading.Unreadable(Why.NOT_SHARED), today[Part.HOMEWORK])
        assertTrue(today[Part.LESSONS] is Reading.Known)
    }

    @Test fun whatIsNotSetUpIsNeverAskedOnTheNetwork() {
        val today = today()
        assertEquals(List(4) { Reading.NotSetUp }, listOf(Part.LESSONS, Part.EVENTS, Part.TASKS, Part.HOMEWORK).map { today[it] })
        assertTrue("${school.asked} $taskServer", school.asked.isEmpty() && taskServer.isEmpty())
    }
}
