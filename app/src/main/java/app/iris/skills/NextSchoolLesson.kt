package app.iris.skills

import java.time.LocalDateTime
import org.stypox.dicio.iris.untis.LessonState
import org.stypox.dicio.iris.untis.UntisExam
import org.stypox.dicio.iris.untis.UntisLesson

/** Select one real lesson. "Next" is upcoming; "now" may use the running lesson. Dates are never discarded. */
object NextSchoolLesson {
    fun select(lessons: List<UntisLesson>, exams: List<UntisExam>, now: LocalDateTime, current: Boolean): SchoolBlock? {
        val blocks = (lessons.map { it.date } + exams.map { it.date }).distinct().sorted()
            .flatMap { SchoolSchedule.day(lessons, exams, it) }
        if (current) blocks.firstOrNull { b ->
            val l = b.lesson
            l.date == now.toLocalDate() && !now.toLocalTime().isBefore(l.start) && now.toLocalTime().isBefore(l.end)
        }?.let { return it }
        return blocks.firstOrNull { b ->
            b.lesson.state != LessonState.CANCELLED && !LocalDateTime.of(b.lesson.date, b.lesson.start).isBefore(now)
        }
    }
}
