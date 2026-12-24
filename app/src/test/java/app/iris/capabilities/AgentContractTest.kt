package app.iris.capabilities

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.host.FakeCalendar
import app.iris.agent.host.FakeSchool
import app.iris.capabilities.calendar.CalendarNext
import app.iris.capabilities.calendar.CalendarShow
import app.iris.capabilities.school.SchoolCancelled
import app.iris.capabilities.school.SchoolExams
import app.iris.capabilities.school.SchoolHomework
import app.iris.capabilities.school.SchoolMessages
import app.iris.capabilities.school.SchoolNextLesson
import app.iris.capabilities.school.SchoolTimetable
import java.io.File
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

/** The fields the phone answers with are the ones in the table the core documents, no more and no fewer: whoever changes one side is told about the other. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentContractTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val server = FakeSchool(context)
    private val today = LocalDate.of(2026, 11, 10)
    private val clock = clockAt(today.atTime(7, 0))

    @Before fun begin() = server.signIn()
    @After fun end() = server.signOut()

    /** What stands as code in the second column of the [module]'s rows, and of the rows without an action below them. */
    private fun documented(module: String): Set<String> {
        val table = File("../core/docs/AI_INTEGRATION.md").readText().substringAfter("#### What the phone returns").substringBefore("\n#### ")
        var ours = false
        val code = table.lines().filter { it.startsWith("| ") }.filter { row ->
            val action = row.split("|")[1].trim()
            if (action.isNotEmpty()) ours = action.startsWith("`$module.")
            ours
        }.flatMap { row -> Regex("`([^`]+)`").findAll(row.split("|", limit = 3)[2]).map { it.groupValues[1] } }
        // an action a field refers to, a code and an argument are no fields
        return code.filter { "." !in it }.flatMap { Regex("[a-z_]+").findAll(it).map { m -> m.value } }.toSet() - setOf("denied", "failed", "unavailable", "message")
    }

    private fun fields(value: Any?): Set<String> = when (value) {
        is JSONObject -> value.keys().asSequence().flatMap { setOf(it) + fields(value.get(it)) }.toSet()
        is JSONArray -> (0 until value.length()).flatMap { fields(value.get(it)) }.toSet()
        else -> emptySet()
    }
    private fun answered(vararg questions: Capability) = questions.flatMap { fields(it.ask().json().apply { assertEquals(true, remove("ok")) }) }.toSet()

    @Test fun school() {
        val short = JSONArray().put(JSONObject().put("name", "D").put("longname", "Deutsch"))
        server.lessons(server.lesson(today, 750, 800, "Kunst", "code" to "cancelled"), server.lesson(today, 800, 845, "D", "code" to "cancelled").put("su", short),
            server.lesson(today, 800, 845, "Mathematik", "code" to "irregular", "substText" to "Vertretung"))
        server.answers["api/exams"] = """{"data":{"exams":[{"examDate":${server.number(today)},"subject":"Kunst","name":"Klausur 1","rooms":["R2"]}]}}"""
        server.answers["api/homeworks/lessons"] = """{"data":{"lessons":[],"homeworks":[{"lessonId":1,"text":"Skizze"}]}}"""
        server.answers["api/token/new"] = "example-token"
        server.answers["api/rest/view/v1/messages"] = """{"incomingMessages":[{"subject":"Wandertag","sender":{"displayName":"Frau Beispiel"},"sentDateTime":"2026-11-09T07:30:00"}]}"""
        val lessons = arrayOf(SchoolTimetable(server.untis, clock), SchoolCancelled(server.untis, clock), SchoolNextLesson(server.untis, clock))
        val full = answered(*lessons, SchoolHomework(server.untis, clock), SchoolExams(server.untis, clock), SchoolMessages(server.untis))
        server.answers["api/exams"] = "no json"
        assertEquals(documented("school").sorted(), (full + answered(*lessons)).sorted())
    }

    @Test fun calendar() {
        FakeCalendar({}, *Array(27) { FakeCalendar.event("Klassenfahrt", today, 8, 40) }).install(context)
        assertEquals(documented("calendar").sorted(), answered(CalendarShow(context, clock), CalendarNext(context, clock)).sorted())
    }
}
