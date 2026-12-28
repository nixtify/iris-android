package app.iris.capabilities.school

import app.iris.assistant.LessonMark
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.SchoolBlock
import app.iris.skills.SchoolSchedule
import app.iris.skills.UntisService
import app.iris.skills.lessonMark
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.untis.UntisLesson
import org.stypox.dicio.iris.untis.UntisRequest
import org.stypox.dicio.iris.untis.UntisView

/** The lessons of one or several days. A day without lessons is there too: only then is it a free day and not one nobody asked about. */
internal class SchoolTimetable @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.timetable"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val from = args.date("date") ?: LocalDate.now(clock)
        val plan = plan(from, from.plusDays(args.int("days", 1) - 1L))
        val days = plan.days.entries.json { (date, blocks) ->
            val untimed = plan.untimed.filter { it.date == date }
            JSONObject().put("date", date.toString()).put("lessons", blocks.json(::lesson)).apply {
                if (untimed.isNotEmpty()) put("exams", untimed.json { JSONObject().put("subject", untis.displaySubject(it.about)).put("kind", it.name).put("room", SchoolSchedule.rooms(it.rooms)) })
            }
        }
        return found(plan.complete(JSONObject().put("days", days)), untis.timetableCard(plan.lessons, UntisView.TIMETABLE, args.locale, plan.exams))
    }
}

/** What differs from the regular timetable: cancelled, changed, special, and exams; the lessons under them are named with them. */
internal class SchoolCancelled @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.cancelled"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val from = args.date("date") ?: LocalDate.now(clock)
        val plan = plan(from, from.plusDays(args.int("days", 5) - 1L))
        val changed = plan.days.values.flatten().filter { lessonMark(it.lesson) != LessonMark.REGULAR }
        return found(plan.complete(JSONObject().put("changes", changed.json(::dated))), untis.timetableCard(plan.lessons, UntisView.CANCELLED, args.locale, plan.exams))
    }
}

/** The next lesson, or the next one of a subject. When that one does not take place, also the next that does. */
internal class SchoolNextLesson @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.next_lesson"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val now = LocalDateTime.now(clock); val from = now.toLocalDate(); val to = from.plusDays(DAYS_AHEAD)
        val subject = args.text("subject")
        // an exam may have no subject, only a name
        fun asked(l: UntisLesson) = matches(l.subject.ifBlank { l.info }, subject)
        val plan = plan(from, to)
        val ahead = plan.days.values.flatten().filter { it.lesson.date.atTime(it.lesson.start) >= now }
        val next = ahead.firstOrNull { asked(it.lesson) || it.replaced.any(::asked) }
        val data = JSONObject().known("lesson", next?.let(::dated))
        fun takesPlace(block: SchoolBlock) = asked(block.lesson) && lessonMark(block.lesson) != LessonMark.CANCELLED
        if (next != null && !takesPlace(next)) data.known("then", ahead.drop(ahead.indexOf(next)).firstOrNull(::takesPlace)?.let(::dated))
        val shown = UntisRequest(UntisView.NEXT_LESSON, from, to, explicit = false, asOf = now)
        return found(plan.complete(data), untis.singleLessonAnswer(listOfNotNull(next?.lesson), plan.untimed.filter { matches(it.about, subject) }, shown, args.locale).card)
    }

    private companion object {
        /** Untis answers two weeks at a time, today included. */
        const val DAYS_AHEAD = 13L
    }
}
