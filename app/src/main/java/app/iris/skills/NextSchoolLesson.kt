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
            l.date == now.toLocalDate() && !now.toLocalTime().isBefore(l.start) && now.toLocalTime().isBefore(l.end) && !mostlyOver(l, now)
        }?.let { return it }
        // The next block is reported as it is, even when cancelled ("Ausfall"): never fall back to a later lesson.
        return blocks.firstOrNull { b -> !LocalDateTime.of(b.lesson.date, b.lesson.start).isBefore(now) }
    }

    /** A lesson that is at least 80 % over no longer counts as "now"; the next one is meant. */
    private fun mostlyOver(l: UntisLesson, now: LocalDateTime): Boolean {
        val total = SchoolSchedule.durationMinutes(l) * 60L
        if (total <= 0 || l.state == LessonState.EXAM) return false
        val elapsed = java.time.Duration.between(l.start, now.toLocalTime()).seconds
        return elapsed * 100 >= total * 80
    }
}
