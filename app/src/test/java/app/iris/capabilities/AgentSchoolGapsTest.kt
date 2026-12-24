package app.iris.capabilities

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeSchool
import app.iris.capabilities.school.SchoolCancelled
import app.iris.capabilities.school.SchoolHomework
import app.iris.capabilities.school.SchoolMessages
import app.iris.capabilities.school.SchoolNextLesson
import app.iris.capabilities.school.SchoolTimetable
import java.io.IOException
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Where the school's data is easily taken for something else: a lesson under another one, a free day, exams nobody could read. Invented, on a Tuesday at nine. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentSchoolGapsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val server = FakeSchool(context)
    private val today = LocalDate.of(2026, 11, 10)
    private val tomorrow = today.plusDays(1)
    private val clock = clockAt(today.atTime(9, 0))
    private val timetable = SchoolTimetable(server.untis, clock)
    private val cancelled = SchoolCancelled(server.untis, clock)
    private val next = SchoolNextLesson(server.untis, clock)

    @Before fun begin() = server.signIn()
    @After fun end() = server.signOut()

    private fun exam(day: LocalDate, subject: String, time: String = "") = """{"data":{"exams":[{"examDate":${server.number(day)},$time"subject":"$subject","name":"Klausur 1","rooms":["R2"]}]}}"""
    private fun JSONObject.lessons(day: Int = 0) = getJSONArray("days").getJSONObject(day).getJSONArray("lessons").objects()
    private fun JSONObject.brief(name: String) = optJSONObject(name)?.run { "${getString("subject")} ${getString("date")} ${getString("state")}" }

    /** Maths stands in for German: the homework for German is still there, so its cancelled lesson must be, too. */
    @Test fun aLessonNamesTheOnesItTakesThePlaceOf() {
        server.lessons(server.lesson(tomorrow, 800, 845, "Deutsch", "code" to "cancelled"), server.lesson(tomorrow, 800, 845, "Mathematik", "code" to "irregular", "substText" to "Vertretung"),
            server.lesson(tomorrow, 1000, 1045, "Englisch"))
        server.answers["api/exams"] = exam(tomorrow, "Physik", """"startTime":1000,"endTime":1045,""")
        val lessons = timetable.ask("date" to "$tomorrow").json().lessons()
        assertEquals(listOf("Mathematik" to """[{"subject":"Deutsch","state":"cancelled"}]""", "Physik" to """[{"subject":"Englisch","state":"regular"}]"""), lessons.map { it.getString("subject") to it.getString("replaces") })
        assertEquals(listOf("Vertretung", "Klausur 1"), lessons.map { it.getString("info") })
        val changes = cancelled.ask("date" to "$tomorrow").json().getJSONArray("changes").objects()
        assertEquals(lessons.map { it.put("date", "$tomorrow").toString() }, changes.map { it.toString() })
    }

    @Test fun aSubjectHasItsShortNameWhenThatIsAnother() {
        val german = server.lesson(today, 1000, 1045, "D").put("su", JSONArray().put(JSONObject().put("name", "D").put("longname", "Deutsch")))
        server.lessons(german, server.lesson(today, 1100, 1145, "Mathematik"), server.lesson(today, 1200, 1245, "E G2 (Englisch GK 2)"))
        assertEquals(listOf("Deutsch D", "Mathematik -", "Englisch GK 2 -"), timetable.ask().json().lessons().map { "${it.getString("subject")} ${it.optString("short", "-")}" })
    }

    /** "Is anything cancelled this week?" asks without a number of days. */
    @Test fun changesAreLookedForInFiveDays() {
        server.lessons(server.lesson(today.plusDays(4), 800, 845, "Deutsch", "code" to "cancelled"), server.lesson(today.plusDays(5), 800, 845, "Kunst", "code" to "cancelled"))
        fun found(vararg args: Pair<String, Any>) = cancelled.ask(*args).json().getJSONArray("changes").objects().map { it.getString("subject") }
        assertEquals(listOf("Deutsch"), found())
        assertEquals(emptyList<String>(), found("days" to 1))
    }

    @Test fun aCancelledNextLessonComesWithTheOneThatTakesPlace() {
        server.lessons(server.lesson(today, 950, 1035, "Deutsch", "code" to "cancelled"), server.lesson(today, 1100, 1145, "Kunst"), server.lesson(tomorrow, 800, 845, "Deutsch", "code" to "cancelled"),
            server.lesson(tomorrow, 800, 845, "Mathematik", "code" to "irregular"), server.lesson(tomorrow.plusDays(1), 800, 845, "Deutsch"))
        fun answer(vararg args: Pair<String, Any>) = next.ask(*args).json().run { listOf(brief("lesson"), if (has("then")) brief("then") ?: "none" else null) }
        assertEquals(listOf("Deutsch $today cancelled", "Kunst $today regular"), answer())
        assertEquals(listOf("Deutsch $today cancelled", "Deutsch ${tomorrow.plusDays(1)} regular"), answer("subject" to "Deutsch"))
        assertEquals("nothing to add", listOf("Kunst $today regular", null), answer("subject" to "Kunst"))
        server.lessons(server.lesson(tomorrow, 800, 845, "Deutsch"), server.lesson(tomorrow, 800, 845, "Ausflug", "code" to "irregular"))
        assertEquals("German is under a trip", listOf("Ausflug $tomorrow irregular", "none"), answer("subject" to "Deutsch"))
    }

    /** No exam in the timetable means nothing when they could not be read, or when the school does not say at what time. */
    @Test fun examsThatAreNotAmongTheLessonsAreNamed() {
        server.lessons(server.lesson(today, 950, 1035, "Deutsch"))
        val questions = listOf(timetable, cancelled, next)
        for (question in questions) assertEquals(false, question.ask().json().has("missing"))
        server.answers["api/exams"] = "no json"
        for (question in questions) assertEquals("""{"exams":"failed"}""", question.ask().json().getString("missing"))
        // a day with nothing but an exam is empty then, and only this says why
        server.lessons()
        assertEquals("""{"ok":true,"days":[{"date":"$today","lessons":[]}],"missing":{"exams":"failed"}}""", timetable.said())
        assertEquals("""{"ok":true,"changes":[],"missing":{"exams":"failed"}}""", cancelled.said())
        server.lessons(server.lesson(today, 950, 1035, "Deutsch"))
        server.before = { if (it == "api/exams") throw IOException() }
        assertEquals(1, timetable.ask().json().lessons().size)
        server.before = {}
        server.answers["api/exams"] = exam(today, "Deutsch")
        assertEquals("""[{"subject":"Deutsch","kind":"Klausur 1","room":"R2"}]""", timetable.ask().json().getJSONArray("days").getJSONObject(0).getString("exams"))
    }

    @Test fun messagesSayWhoWroteAndWhen() {
        server.answers["api/token/new"] = "example-token"
        server.answers["api/rest/view/v1/messages"] = """{"incomingMessages":[{"subject":"Wandertag","sender":{"displayName":"Frau Beispiel"},"sentDateTime":"2026-11-09T07:30:00","contentPreview":"Bitte Regenjacke","isRead":false},{"subject":"Mensa"}]}"""
        assertEquals("""{"ok":true,"messages":[{"subject":"Wandertag","text":"Bitte Regenjacke","unread":true,"from":"Frau Beispiel","sent":"2026-11-09"},{"subject":"Mensa","text":"","unread":false}]}""", SchoolMessages(server.untis).said())
    }

    @Test fun homeworkWithoutADayIsStillThere() {
        server.answers["api/homeworks/lessons"] = """{"data":{"lessons":[{"id":1,"subject":"Kunst"}],"homeworks":[{"lessonId":1,"text":"Skizze"}]}}"""
        assertEquals("""{"ok":true,"homework":[{"due":null,"subject":"Kunst","text":"Skizze","done":false}]}""", SchoolHomework(server.untis, clock).said())
    }
}
