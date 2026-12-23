package app.iris.agent.host

import app.iris.assistant.LessonMark
import app.iris.capabilities.hhmm
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.NextSchoolLesson
import app.iris.skills.SchoolSchedule
import app.iris.skills.UntisService
import app.iris.skills.lessonMark
import com.anisync.android.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.json.JSONObject
import org.stypox.dicio.iris.dialog.SubjectMatch
import org.stypox.dicio.iris.untis.UntisClient
import org.stypox.dicio.iris.untis.UntisException
import org.stypox.dicio.iris.untis.UntisExam
import org.stypox.dicio.iris.untis.UntisFailure
import org.stypox.dicio.iris.untis.UntisLesson
import org.stypox.dicio.iris.untis.UntisRequest
import org.stypox.dicio.iris.untis.UntisView

/**
 * School data from Untis. Lessons come with times, rooms, teachers and their state; first and last lessons, breaks and free
 * periods the model works out itself. A subject narrows the answer, as the school spells it or as it is spoken.
 */
internal class SchoolActions(private val untis: UntisService) {

    val actions: Map<String, HostAction> = mapOf(
        "school.next_lesson" to { a -> ask { nextLesson(it, a.text("subject")) } },
        "school.timetable" to { a -> ask { timetable(it, a.date("date") ?: LocalDate.now(), a.int("days", 1)) } },
        "school.cancelled" to { a -> ask { changes(it, a.date("date") ?: LocalDate.now(), a.int("days", 1)) } },
        "school.homework" to { a -> ask { homework(it, a.int("days", 7), a.text("subject")) } },
        "school.exams" to { a -> ask { exams(it, a.int("days", 30), a.text("subject")) } },
        "school.messages" to { ask { messages(it) } },
    )

    /** An open connection to the school's server. */
    private class Desk(val client: UntisClient, val session: UntisClient.Session) {
        suspend fun lessons(from: LocalDate, to: LocalDate) = client.timetable(session, from, to)
        /** Exams run at the same time as lessons and name them; a school that does not share them still has a timetable. */
        suspend fun examsOrNone(from: LocalDate, to: LocalDate) = try { client.exams(session, from, to) } catch (_: UntisException) { emptyList() }
    }

    private suspend fun HostTurn.ask(question: suspend (Desk) -> JSONObject): JSONObject {
        status(R.string.agent_status_school)
        return try { untis.connected { question(Desk(untis.client, it)) } } catch (e: UntisException) { refused(e.failure) }
    }

    private fun HostTurn.refused(f: UntisFailure): JSONObject = failure(when (f) {
        UntisFailure.SETUP -> "unavailable"
        UntisFailure.LOGIN, UntisFailure.NO_RIGHT -> "denied"
        UntisFailure.NETWORK, UntisFailure.BLOCKED, UntisFailure.FAILED -> "failed"
    }, untis.failureText(f, !german))

    private fun matches(subject: String, wanted: String?) = wanted == null || SubjectMatch.matches(untis.displaySubject(subject), wanted)
    private val UntisExam.about: String get() = subject.ifBlank { name }

    private suspend fun HostTurn.nextLesson(desk: Desk, subject: String?): JSONObject {
        val from = LocalDate.now(); val to = from.plusDays(MAX_SPAN - 1)
        val lessons = desk.lessons(from, to); val exams = desk.examsOrNone(from, to)
        show(untis.singleLessonAnswer(lessons, exams, UntisRequest(UntisView.NEXT_LESSON, from, to, explicit = false, subjectHint = subject), locale).card)
        val next = NextSchoolLesson.select(lessons.filter { matches(it.subject, subject) }, exams.filter { matches(it.about, subject) }, LocalDateTime.now(), false)
        return success().known("lesson", next?.lesson?.let { lesson(it).put("date", it.date.toString()) })
    }

    private suspend fun HostTurn.timetable(desk: Desk, from: LocalDate, days: Int): JSONObject {
        val to = from.plusDays(days - 1L)
        val lessons = desk.lessons(from, to); val exams = desk.examsOrNone(from, to)
        show(untis.timetableCard(lessons, UntisView.TIMETABLE, locale, exams))
        return success().put("days", planned(lessons, exams).entries.json { (date, blocks) ->
            JSONObject().put("date", date.toString()).put("lessons", blocks.json(::lesson))
        })
    }

    private suspend fun HostTurn.changes(desk: Desk, from: LocalDate, days: Int): JSONObject {
        val to = from.plusDays(days - 1L)
        val lessons = desk.lessons(from, to); val exams = desk.examsOrNone(from, to)
        show(untis.timetableCard(lessons, UntisView.CANCELLED, locale, exams))
        val changed = planned(lessons, exams).values.flatten().filter { lessonMark(it) != LessonMark.REGULAR }
        return success().put("changes", changed.json { lesson(it).put("date", it.date.toString()) })
    }

    /** What takes place on each day, substitutions and exams already in place of the lessons they replace. */
    private fun planned(lessons: List<UntisLesson>, exams: List<UntisExam>): Map<LocalDate, List<UntisLesson>> =
        (lessons.map { it.date } + exams.map { it.date }).distinct().sorted()
            .associateWith { day -> SchoolSchedule.day(lessons, exams, day).map { it.lesson }.sortedBy { it.start } }

    private suspend fun HostTurn.homework(desk: Desk, days: Int, subject: String?): JSONObject {
        val from = LocalDate.now(); val to = from.plusDays(days.toLong())
        val found = desk.client.homework(desk.session, from, to).filter { h -> (h.dueDate == null || h.dueDate in from..to) && matches(h.subject, subject) }
        show(untis.homeworkCard(found, locale))
        return success().put("homework", found.json {
            JSONObject().known("due", it.dueDate?.toString()).put("subject", untis.displaySubject(it.subject))
                .put("text", it.text.replace(SPACES, " ").take(MAX_TEXT)).put("done", it.completed)
        })
    }

    private suspend fun HostTurn.exams(desk: Desk, days: Int, subject: String?): JSONObject {
        val from = LocalDate.now(); val to = from.plusDays(days.toLong())
        val found = desk.client.exams(desk.session, from, to).filter { it.date in from..to && matches(it.about, subject) }
            .sortedWith(compareBy<UntisExam> { it.date }.thenBy { it.start ?: LocalTime.MIN })
        show(untis.examsCard(found, locale))
        return success().put("exams", found.json {
            JSONObject().put("date", it.date.toString()).known("start", it.start?.hhmm()).known("end", it.end?.hhmm())
                .put("subject", untis.displaySubject(it.about)).put("kind", it.name).put("room", SchoolSchedule.rooms(it.rooms))
        })
    }

    private suspend fun HostTurn.messages(desk: Desk): JSONObject {
        val found = desk.client.messages(desk.session).take(MAX_MESSAGES)
        show(untis.messagesCard(found, locale))
        return success().put("messages", found.json { JSONObject().put("subject", it.subject).put("text", it.preview.take(MAX_TEXT)).put("unread", it.unread) })
    }

    private fun lesson(l: UntisLesson): JSONObject = JSONObject()
        .put("start", l.start.hhmm()).put("end", l.end.hhmm()).put("subject", untis.displaySubject(l.subject))
        .put("room", SchoolSchedule.rooms(l.room)).put("teacher", l.teacher).put("state", when (lessonMark(l)) {
            LessonMark.CANCELLED -> "cancelled"
            LessonMark.EXAM -> "exam"
            LessonMark.CHANGED -> "changed"
            LessonMark.SPECIAL, LessonMark.TRIP -> "irregular"
            LessonMark.REGULAR -> "regular"
        })

    private companion object {
        /** Untis answers two weeks at a time. */
        const val MAX_SPAN = 14L
        const val MAX_TEXT = 500
        const val MAX_MESSAGES = 10
        val SPACES = Regex("\\s+")
    }
}
