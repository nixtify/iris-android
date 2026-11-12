package app.iris.skills

import java.time.Duration
import java.time.LocalDate
import java.util.Locale
import org.stypox.dicio.iris.untis.LessonState
import org.stypox.dicio.iris.untis.UntisExam
import org.stypox.dicio.iris.untis.UntisLesson

/** One actual place to be, with the ordinary lessons it replaces kept for an explicit follow-up. */
data class SchoolBlock(val lesson: UntisLesson, val replaced: List<UntisLesson> = emptyList())

/** Pure shared projection for timetable cards, text, speech and room selection. */
object SchoolSchedule {
    private val tripWords = Regex("(?iu)\\b(?:ausflug|exkursion|klassenfahrt|studienfahrt|wandertag|fahrt|praktikum|projekt|besuch|museum|unterrichtsgang)\\b")
    /**
     * An event, not a lesson. An ordinary lesson never becomes an event because of a word in its info text;
     * the info text only counts for special (irregular) entries.
     */
    fun isTrip(lesson: UntisLesson) = lesson.state != LessonState.CANCELLED && lesson.state != LessonState.EXAM &&
        (tripWords.containsMatchIn(lesson.subject) ||
            (lesson.state == LessonState.IRREGULAR && (tripWords.containsMatchIn(lesson.info) || lesson.room.isBlank())))
    fun blocks(lesson: UntisLesson) = lesson.state != LessonState.CANCELLED &&
        (lesson.state == LessonState.EXAM || lesson.state == LessonState.IRREGULAR || isTrip(lesson))

    fun rooms(raw: String): String = raw.split(Regex("[,;|\\n]+|\\s+/\\s+"))
        .map { it.trim().replace(Regex("\\s+"), " ").replace(Regex("(?iu)^(?:raum|room)\\s+"), "") }
        .filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }.joinToString(", ")

    fun durationMinutes(lesson: UntisLesson): Int = Duration.between(lesson.start, lesson.end).toMinutes().toInt().coerceAtLeast(0)

    fun day(lessons: List<UntisLesson>, exams: List<UntisExam>, date: LocalDate): List<SchoolBlock> {
        val source = lessons.filter { it.date == date && it.end > it.start }.map { it.copy(room = rooms(it.room)) }.toMutableList()
        exams.filter { it.date == date && it.start != null && it.end != null && it.end > it.start }.forEach { exam ->
            val start = exam.start ?: return@forEach
            val end = exam.end ?: return@forEach
            val overlapsKnownExam = source.any { l -> l.state == LessonState.EXAM && l.start < end && start < l.end &&
                (subjectKey(l.subject) == subjectKey(exam.subject) || exam.subject.isBlank()) }
            if (!overlapsKnownExam) source += UntisLesson(date, start, end, exam.subject, rooms(exam.rooms), "", "", LessonState.EXAM, exam.name)
        }
        val merged = mutableListOf<UntisLesson>()
        // Interleaved ordinary lessons must not prevent adjacent parts of the same exam/event merging.
        source.filter(::blocks).groupBy { Triple(it.state, subjectKey(it.subject), if (it.state == LessonState.EXAM) "" else it.info) }.values.forEach { group ->
            var current: UntisLesson? = null
            group.sortedBy { it.start }.forEach { item ->
                val previous = current
                // A school recess (including the common 30-minute break) does not split an exam.
                if (previous != null && Duration.between(previous.end, item.start).toMinutes() <= 45) {
                    current = previous.copy(end = maxOf(previous.end, item.end), room = rooms(previous.room + "," + item.room),
                        teacher = (previous.teacher.split(",") + item.teacher.split(",")).map { it.trim() }.filter(String::isNotBlank).distinct().joinToString(", "),
                        info = previous.info.ifBlank { item.info })
                } else {
                    previous?.let { merged += it }
                    current = item
                }
            }
            current?.let { merged += it }
        }
        val ordinary = source.filterNot(::blocks).distinct()
        val hidden = ordinary.filter { l -> merged.any { b -> covers(l, b) } }
        val normal = ordinary.filterNot { it in hidden }.sortedBy { it.start }
        val doubleLessons = mutableListOf<UntisLesson>()
        normal.forEach { l ->
            val previous = doubleLessons.lastOrNull()
            if (previous != null && previous.subject == l.subject && previous.room == l.room && previous.state == l.state &&
                Duration.between(previous.end, l.start).toMinutes() in 0..10) doubleLessons[doubleLessons.lastIndex] = previous.copy(end = l.end)
            else doubleLessons += l
        }
        return (doubleLessons.map { SchoolBlock(it) } + merged.map { b ->
            SchoolBlock(b, hidden.filter { covers(it, b) }.sortedBy { it.start })
        }).sortedBy { it.lesson.start }
    }

    private fun overlaps(a: UntisLesson, b: UntisLesson) = a.date == b.date && a.start < b.end && b.start < a.end

    /** An event hides an ordinary lesson only if it covers at least half of it; a short overlap leaves it visible. */
    private fun covers(l: UntisLesson, b: UntisLesson): Boolean {
        if (!overlaps(l, b)) return false
        val common = Duration.between(maxOf(l.start, b.start), minOf(l.end, b.end)).toMinutes()
        return common * 2 >= durationMinutes(l)
    }
    private fun subjectKey(raw: String) = (Regex("\\(([^)]+)\\)").find(raw)?.groupValues?.get(1) ?: raw)
        .lowercase(Locale.ROOT).replace(Regex("\\b(?:lk|gk|kurs)\\s*\\d*\\b"), "").replace(Regex("\\s+"), " ").trim()
}
