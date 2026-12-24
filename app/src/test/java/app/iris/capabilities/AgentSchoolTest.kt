package app.iris.capabilities

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeSchool
import app.iris.assistant.ChatCard
import app.iris.capabilities.school.SchoolCancelled
import app.iris.capabilities.school.SchoolExams
import app.iris.capabilities.school.SchoolHomework
import app.iris.capabilities.school.SchoolMessages
import app.iris.capabilities.school.SchoolNextLesson
import app.iris.capabilities.school.SchoolTimetable
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The school's answers for the model, from an invented server, on a Tuesday at nine. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentSchoolTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val server = FakeSchool(context)
    private val today = LocalDate.of(2026, 11, 10)
    private val tomorrow = today.plusDays(1)
    private val clock = clockAt(today.atTime(9, 0))
    private val timetable = SchoolTimetable(server.untis, clock)
    private val all = listOf(timetable, SchoolCancelled(server.untis, clock), SchoolNextLesson(server.untis, clock), SchoolHomework(server.untis, clock), SchoolExams(server.untis, clock), SchoolMessages(server.untis))

    @Before fun begin() = server.signIn()
    @After fun end() = server.signOut()

    /** The logout runs on its own; nobody waits for it but this test. */
    private fun everyLoginIsClosed() {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (server.asked.count { it == "logout" } < server.asked.count { it == "authenticate" } && System.nanoTime() < end) Thread.sleep(10)
        assertEquals(server.asked.count { it == "authenticate" }, server.asked.count { it == "logout" })
    }

    @Test fun lessonsComeWithTimeRoomTeacherAndState() {
        server.lessons(server.lesson(tomorrow, 800, 845, "Mathematik"), server.lesson(tomorrow, 850, 935, "Deutsch", "code" to "cancelled"))
        val result = timetable.ask("date" to "$tomorrow")
        val math = """{"start":"08:00","end":"08:45","subject":"Mathematik","room":"R1","teacher":"MUS","state":"regular"}"""
        val german = """{"start":"08:50","end":"09:35","subject":"Deutsch","room":"R1","teacher":"MUS","state":"cancelled"}"""
        assertEquals("""{"ok":true,"days":[{"date":"$tomorrow","lessons":[$math,$german]}]}""", result.json().toString())
        assertTrue(result.cards.single() is ChatCard.Timetable)
        assertEquals("""{"ok":true,"changes":[${german.dropLast(1)},"date":"$tomorrow"}]}""", SchoolCancelled(server.untis, clock).said("date" to "$tomorrow"))
        everyLoginIsClosed()
    }

    @Test fun theNextLessonIsTheFirstThatTakesPlaceFromNowOn() {
        server.lessons(server.lesson(today, 800, 845, "Sport"), server.lesson(today, 950, 1035, "Deutsch"), server.lesson(tomorrow, 800, 845, "Mathematik"))
        val next = SchoolNextLesson(server.untis, clock)
        fun lesson(vararg args: Pair<String, Any>) = next.ask(*args).json().optJSONObject("lesson")?.run { getString("subject") + " " + getString("date") + " " + getString("start") }
        assertEquals("Deutsch $today 09:50", lesson())
        assertEquals("Mathematik $tomorrow 08:00", lesson("subject" to "Mathe"))
        assertEquals("""{"ok":true,"lesson":null}""", next.said("subject" to "Physik"))
    }

    @Test fun homeworkAndExamsAreNarrowedToASubject() {
        server.answers["api/homeworks/lessons"] = """{"data":{"lessons":[{"id":1,"subject":"Mathematik"},{"id":2,"subject":"Deutsch"}],"homeworks":[
            {"lessonId":1,"dueDate":${server.number(tomorrow)},"text":"S. 12 Nr. 3","completed":false},{"lessonId":2,"dueDate":${server.number(tomorrow)},"text":"Gedicht lernen","completed":true}]}}"""
        server.answers["api/exams"] = """{"data":{"exams":[{"examDate":${server.number(tomorrow)},"startTime":1000,"endTime":1130,"subject":"Mathematik","name":"Klausur 1","rooms":["R1"]}]}}"""
        val homework = SchoolHomework(server.untis, clock); val exams = SchoolExams(server.untis, clock)
        assertEquals(2, homework.ask().json().getJSONArray("homework").length())
        assertEquals("""{"ok":true,"homework":[{"due":"$tomorrow","subject":"Mathematik","text":"S. 12 Nr. 3","done":false}]}""", homework.said("subject" to "Mathematik"))
        assertEquals("""{"ok":true,"exams":[{"date":"$tomorrow","start":"10:00","end":"11:30","subject":"Mathematik","kind":"Klausur 1","room":"R1"}]}""", exams.said())
        assertEquals("""{"ok":true,"exams":[]}""", exams.said("subject" to "Deutsch"))
    }

    /** Nothing there is an answer; it must never look like a server that did not answer, or the other way round. */
    @Test fun nothingFoundIsNotAFailure() {
        server.lessons()
        server.answers["api/homeworks/lessons"] = """{"data":{"lessons":[],"homeworks":[]}}"""
        assertEquals("""{"ok":true,"days":[{"date":"$today","lessons":[]},{"date":"$tomorrow","lessons":[]}]}""", timetable.said("days" to 2))
        assertEquals("""{"ok":true,"changes":[]}""", SchoolCancelled(server.untis, clock).said())
        assertEquals("""{"ok":true,"homework":[]}""", SchoolHomework(server.untis, clock).said())
    }

    /** What a server in trouble or of another version might send. It does not say that there is no school. */
    @Test fun anAnswerNobodyCanReadIsAFailure() {
        val lists = listOf("getTimetable", "api/homeworks/lessons", "api/exams", "api/rest/view/v1/messages")
        server.answers["api/token/new"] = "T"
        val otherNames = """{"result":[{"tag":1}],"data":{"homeworks":[{"tag":1}],"exams":[{"tag":1}]},"incomingMessages":[{"tag":1}]}"""
        for (answer in listOf("""{"errorCode":"E1"}""", """{"result":null,"data":{}}""", "<html>Wartung</html>", otherNames)) {
            for (list in lists) server.answers[list] = answer
            for (question in all) assertFails(HostResult.Code.FAILED, question.ask())
        }
        for (list in lists) server.answers[list] = """{"result":[],"data":{"homeworks":[],"exams":[]},"incomingMessages":[]}"""
        for (question in all) assertTrue(question.action, question.ask() is HostResult.Ok)
        // one entry that cannot be read does not cost the others
        server.lessons(JSONObject("""{"tag":1}"""), server.lesson(tomorrow, 800, 845, "Mathematik"))
        assertTrue(timetable.said("date" to "$tomorrow").contains("Mathematik"))
    }

    @Test fun whatGoesWrongIsNamedForEveryQuestion() {
        for (question in all) {
            server.answers["authenticate"] = """{"error":{"code":-8504}}"""
            val refused = question.ask()
            assertFails(HostResult.Code.DENIED, refused)
            assertTrue(refused.json().getString("message").contains("Anmeldung"))
            assertTrue(question.ask(locale = Locale.ENGLISH).json().getString("message").contains("login", ignoreCase = true))
            server.before = { throw IOException() }
            assertFails(HostResult.Code.FAILED, question.ask())
            server.before = {}
            server.signOut()
            assertFails(HostResult.Code.UNAVAILABLE, question.ask())
            server.signIn()
        }
    }

    /** The user goes on while the school's server takes its time: nobody waits for it, and the session does not stay open there. */
    @Test fun aQuestionThatEndsInTheMiddleStillLogsOut() {
        val asked = CountDownLatch(1); val goOn = CountDownLatch(1)
        server.before = { if (it == "getTimetable") { asked.countDown(); goOn.await(20, TimeUnit.SECONDS) } }
        try {
            runBlocking {
                val line = launch(Dispatchers.IO) { Capabilities(setOf(timetable)).run(timetable.action, HostArgs(JSONObject(), Locale.GERMAN)) }
                assertTrue(asked.await(20, TimeUnit.SECONDS))
                val before = System.nanoTime()
                line.cancelAndJoin()
                assertTrue("waited for the server", System.nanoTime() - before < TimeUnit.SECONDS.toNanos(3))
            }
            everyLoginIsClosed()
        } finally { goOn.countDown() }
    }
}
