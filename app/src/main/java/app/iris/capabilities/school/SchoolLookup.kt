package app.iris.capabilities.school

import app.iris.assistant.ChatCard
import app.iris.assistant.LessonMark
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.hhmm
import app.iris.skills.SchoolSchedule
import app.iris.skills.UntisService
import app.iris.skills.lessonMark
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import org.json.JSONObject
import org.stypox.dicio.iris.dialog.SubjectMatch
import org.stypox.dicio.iris.untis.UntisClient
import org.stypox.dicio.iris.untis.UntisException
import org.stypox.dicio.iris.untis.UntisExam
import org.stypox.dicio.iris.untis.UntisFailure
import org.stypox.dicio.iris.untis.UntisLesson

/**
 * One question to the school's server. Lessons come with times, rooms, teachers and their state; first and last lessons, breaks and free
 * periods the model works out itself. A subject narrows the answer, as the school spells it or as it is spoken.
 */
internal abstract class SchoolLookup(protected val untis: UntisService) : Capability {
    final override val endsWithTurn = true
    /** A login and up to two requests, to a server that may be slow. */
    final override val limit = 30.seconds

    final override suspend fun run(args: HostArgs): HostResult = try {
        untis.connected { Desk(untis.client, it).ask(args) }
    } catch (e: UntisException) {
        HostResult.Failed(when (e.failure) {
            UntisFailure.SETUP -> HostResult.Code.UNAVAILABLE
            UntisFailure.LOGIN, UntisFailure.NO_RIGHT -> HostResult.Code.DENIED
            UntisFailure.NETWORK, UntisFailure.BLOCKED, UntisFailure.FAILED -> HostResult.Code.FAILED
        }, message = untis.failureText(e.failure, en = args.locale.language != "de"))
    }

    protected abstract suspend fun Desk.ask(args: HostArgs): HostResult

    /** An open connection to the school's server. */
    protected class Desk(val client: UntisClient, val session: UntisClient.Session) {
        /** Exams run at the same time as lessons and name them; a school that does not share them still has a timetable. */
        suspend fun plan(from: LocalDate, to: LocalDate) = Plan(client.timetable(session, from, to),
            try { client.exams(session, from, to) } catch (_: UntisException) { emptyList() })
    }

    protected class Plan(val lessons: List<UntisLesson>, val exams: List<UntisExam>) {
        /** What takes place on each day, substitutions and exams already in place of the lessons they replace. */
        val days: Map<LocalDate, List<UntisLesson>> get() = (lessons.map { it.date } + exams.map { it.date }).distinct().sorted()
            .associateWith { day -> SchoolSchedule.day(lessons, exams, day).map { it.lesson }.sortedBy { it.start } }
    }

    /** Nothing found is an answer, not a failure. Then there is no card. */
    protected fun found(data: JSONObject, card: ChatCard?) = HostResult.Ok(data, listOfNotNull(card))

    protected fun matches(subject: String, wanted: String?) = wanted == null || SubjectMatch.matches(untis.displaySubject(subject), wanted)
    protected val UntisExam.about: String get() = subject.ifBlank { name }

    protected fun lesson(l: UntisLesson): JSONObject = JSONObject()
        .put("start", l.start.hhmm()).put("end", l.end.hhmm()).put("subject", untis.displaySubject(l.subject))
        .put("room", SchoolSchedule.rooms(l.room)).put("teacher", l.teacher).put("state", when (lessonMark(l)) {
            LessonMark.CANCELLED -> "cancelled"
            LessonMark.EXAM -> "exam"
            LessonMark.CHANGED -> "changed"
            LessonMark.SPECIAL, LessonMark.TRIP -> "irregular"
            LessonMark.REGULAR -> "regular"
        })

    protected companion object {
        const val MAX_TEXT = 500
    }
}
