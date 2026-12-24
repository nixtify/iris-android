package app.iris.capabilities.school

import app.iris.assistant.ChatCard
import app.iris.assistant.LessonMark
import app.iris.capabilities.Capability
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.hhmm
import app.iris.capabilities.json
import app.iris.skills.SchoolBlock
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
        HostResult.Failed(e.code, message = untis.failureText(e.failure, en = args.locale.language != "de"))
    }

    protected abstract suspend fun Desk.ask(args: HostArgs): HostResult

    /** An open connection to the school's server. */
    protected class Desk(val client: UntisClient, val session: UntisClient.Session) {
        /** Exams run at the same time as lessons and name them; a school that does not share them still has a timetable. */
        suspend fun plan(from: LocalDate, to: LocalDate): Plan {
            val lessons = client.timetable(session, from, to)
            return try { Plan(from, to, lessons, client.exams(session, from, to), null) } catch (e: UntisException) { Plan(from, to, lessons, emptyList(), e.code) }
        }
    }

    /** The lessons of all days from [from] to [to]. [unread]: why the exams could not be read. */
    protected class Plan(from: LocalDate, to: LocalDate, val lessons: List<UntisLesson>, val exams: List<UntisExam>, private val unread: HostResult.Code?) {
        /** What takes place on each day, free ones too; substitutions and exams stand in place of the lessons they replace. */
        val days: Map<LocalDate, List<SchoolBlock>> = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.associateWith { SchoolSchedule.day(lessons, exams, it) }

        /** Exams of which the school names the day and not the time: no block has them. */
        val untimed: List<UntisExam> = exams.filter { val start = it.start; val end = it.end; start == null || end == null || end <= start }

        /** [data], and that the exams are missing in it. */
        fun complete(data: JSONObject): JSONObject = if (unread == null) data else data.put("missing", JSONObject().put("exams", unread.id))
    }

    /** Nothing found is an answer, not a failure. Then there is no card. */
    protected fun found(data: JSONObject, card: ChatCard?) = HostResult.Ok(data, listOfNotNull(card))

    protected fun matches(subject: String, wanted: String?) = wanted == null || SubjectMatch.matches(untis.displaySubject(subject), wanted)
    protected val UntisExam.about: String get() = subject.ifBlank { name }

    protected fun lesson(block: SchoolBlock): JSONObject = block.lesson.let { l ->
        JSONObject().put("start", l.start.hhmm()).put("end", l.end.hhmm()).named(l)
            .put("room", SchoolSchedule.rooms(l.room)).put("teacher", l.teacher).put("state", state(l)).said("info", l.info)
            .apply { if (block.replaced.isNotEmpty()) put("replaces", block.replaced.json { JSONObject().named(it).put("state", state(it)) }) }
    }

    /** The same with its day, where days are mixed. */
    protected fun dated(block: SchoolBlock): JSONObject = lesson(block).put("date", block.lesson.date.toString())

    private fun JSONObject.named(l: UntisLesson) = put("subject", untis.displaySubject(l.subject)).said("short", untis.displaySubject(l.short))

    /** Left out when the school says nothing. */
    protected fun JSONObject.said(name: String, value: String?): JSONObject = if (value.isNullOrBlank()) this else put(name, value)

    private fun state(l: UntisLesson) = when (lessonMark(l)) {
        LessonMark.CANCELLED -> "cancelled"
        LessonMark.EXAM -> "exam"
        LessonMark.CHANGED -> "changed"
        LessonMark.SPECIAL, LessonMark.TRIP -> "irregular"
        LessonMark.REGULAR -> "regular"
    }

    protected companion object {
        const val MAX_TEXT = 500

        private val UntisException.code: HostResult.Code get() = when (failure) {
            UntisFailure.SETUP -> HostResult.Code.UNAVAILABLE
            UntisFailure.LOGIN, UntisFailure.NO_RIGHT -> HostResult.Code.DENIED
            UntisFailure.NETWORK, UntisFailure.BLOCKED, UntisFailure.FAILED -> HostResult.Code.FAILED
        }
    }
}
