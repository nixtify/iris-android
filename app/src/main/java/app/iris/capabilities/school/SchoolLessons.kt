package app.iris.capabilities.school

import app.iris.assistant.LessonMark
import app.iris.capabilities.HostArgs
import app.iris.capabilities.HostResult
import app.iris.capabilities.json
import app.iris.capabilities.known
import app.iris.skills.NextSchoolLesson
import app.iris.skills.UntisService
import app.iris.skills.lessonMark
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import org.json.JSONObject
import org.stypox.dicio.iris.untis.UntisRequest
import org.stypox.dicio.iris.untis.UntisView

/** The lessons of one or several days. */
internal class SchoolTimetable @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.timetable"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val from = args.date("date") ?: LocalDate.now(clock)
        val plan = plan(from, from.plusDays(args.int("days", 1) - 1L))
        return found(JSONObject().put("days", plan.days.entries.json { (date, lessons) -> JSONObject().put("date", date.toString()).put("lessons", lessons.json(::lesson)) }),
            untis.timetableCard(plan.lessons, UntisView.TIMETABLE, args.locale, plan.exams))
    }
}

/** What differs from the regular timetable: cancelled, changed, special, and exams. */
internal class SchoolCancelled @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.cancelled"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val from = args.date("date") ?: LocalDate.now(clock)
        val plan = plan(from, from.plusDays(args.int("days", 1) - 1L))
        val changed = plan.days.values.flatten().filter { lessonMark(it) != LessonMark.REGULAR }
        return found(JSONObject().put("changes", changed.json { lesson(it).put("date", it.date.toString()) }),
            untis.timetableCard(plan.lessons, UntisView.CANCELLED, args.locale, plan.exams))
    }
}

/** The next lesson, or the next one of a subject. */
internal class SchoolNextLesson @Inject constructor(untis: UntisService, private val clock: Clock) : SchoolLookup(untis) {
    override val action = "school.next_lesson"

    override suspend fun Desk.ask(args: HostArgs): HostResult {
        val now = LocalDateTime.now(clock); val from = now.toLocalDate(); val to = from.plusDays(DAYS_AHEAD)
        val subject = args.text("subject")
        val plan = plan(from, to)
        val next = NextSchoolLesson.select(plan.lessons.filter { matches(it.subject, subject) }, plan.exams.filter { matches(it.about, subject) }, now, false)?.lesson
        val asked = UntisRequest(UntisView.NEXT_LESSON, from, to, explicit = false, subjectHint = subject, asOf = now)
        return found(JSONObject().known("lesson", next?.let { lesson(it).put("date", it.date.toString()) }),
            untis.singleLessonAnswer(plan.lessons, plan.exams, asked, args.locale).card)
    }

    private companion object {
        /** Untis answers two weeks at a time, today included. */
        const val DAYS_AHEAD = 13L
    }
}
