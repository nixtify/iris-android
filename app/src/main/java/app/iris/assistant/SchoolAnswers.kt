package app.iris.assistant

import app.iris.skills.UntisService
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import org.stypox.dicio.iris.dialog.Frame
import org.stypox.dicio.iris.dialog.ShownList
import org.stypox.dicio.iris.dialog.Slot
import org.stypox.dicio.iris.dialog.SubjectMatch
import org.stypox.dicio.iris.dialog.TimetableQuery
import org.stypox.dicio.iris.untis.UntisRequest
import org.stypox.dicio.iris.untis.UntisView

/**
 * School questions answered from Untis: lessons, rooms, homework and exams, and questions about the timetable as a whole.
 * Every lesson answer becomes a shown list again, so "and after that?" and "which room?" keep working.
 */
internal class SchoolAnswers(private val untis: UntisService, private val conv: Conversation, private val log: TurnLog) {

    suspend fun answer(frame: Frame, request0: UntisRequest, text: String, de: Boolean, locale: Locale): Reply {
        log.skill = "untis"; log.action = action(request0.view)
        // Homework / exams / room for ONE subject: named in the sentence, the lesson on screen, or (homework) the next lesson; the network says which.
        val hint = subjectHint(frame, text, locale)
        val request = if (hint != null) request0.copy(subjectHint = hint) else request0
        if (frame.heads["tt"] != null && frame.label in setOf("school_timetable", "school_next_lesson", "school_room")) timetableQuery(frame.heads, text, de, locale)?.let { return it }
        val a = untis.answerStructured(request, locale)
        a.shown?.let { conv.dialog.show(it) }
        return if (a.card != null) Reply(a.text, card = a.card, spoken = a.spoken, quiet = true) else Reply(a.text, ok = a.spoken != null, spoken = a.spoken)
    }

    private fun action(view: UntisView): String = when (view) {
        UntisView.TIMETABLE, UntisView.ROOM -> "school.timetable"
        UntisView.CANCELLED -> "school.cancelled"
        UntisView.EXAMS -> "school.exams"
        UntisView.HOMEWORK -> "school.homework"
        UntisView.MESSAGES -> "school.messages"
        UntisView.NEXT_LESSON -> "school.next_lesson"
    }

    /**
     * Questions beyond "next lesson": a day part, the nth lesson, after the big break, the longest day, the end of school, a subject's days, free periods.
     * The network chose the kind (head tt); answered from the fetched weeks; the result is a lesson list again, so "and after that?", "which room?" keep working.
     * Null = ordinary question.
     */
    private suspend fun timetableQuery(heads: Map<String, String>, text: String, de: Boolean, locale: Locale): Reply? {
        if (heads["tt"] == null) return null
        val today = LocalDate.now()
        var fetched: List<Slot>? = null
        if (heads["tt"] == "subject_days") fetched = untis.slotsBetween(today, today.plusDays(13), locale).first
        val q = TimetableQuery.fromHeads(heads, text, today, fetched.orEmpty().map { it.subject }.distinct()) ?: return null
        val (from, to) = TimetableQuery.range(q, today)
        val (slots, error) = if (fetched != null && q.day == null) fetched to null else untis.slotsBetween(from, if (q.day == null) to else from.plusDays(0), locale)
        if (slots == null) return Reply(error ?: (if (de) "Der Stundenplan ist gerade nicht erreichbar." else "The timetable is not reachable right now."), ok = false)
        val r = TimetableQuery.answer(q, slots, today, de)
        if (r.lessons.isNotEmpty()) conv.dialog.show(ShownList("lesson", r.lessons.map { TimetableQuery.toEntity(it, today, de) }, r.focus))
        log.netPath = "timetable query"; log.netPlan = "tt=${heads["tt"]}"
        return Reply(r.text, spoken = r.text)
    }

    /** The subject a school question is about: spelled as the school spells it. Null = all subjects. */
    private suspend fun subjectHint(frame: Frame, text: String, locale: Locale): String? {
        val today = LocalDate.now()
        val h = frame.heads
        return when {
            h["src_subject"] == "ctx" -> conv.dialog.shownFresh()?.takeIf { it.type == "lesson" }?.let { l -> l.items.getOrNull(l.focus)?.title } ?: conv.dialog.recent("lesson")?.title
            h["src_subject"] == "utt" -> {
                val subjects = untis.slotsBetween(today, today.plusDays(13), locale).first?.map { it.subject }?.distinct().orEmpty()
                SubjectMatch.find(text, subjects) ?: text
            }
            frame.label == "school_homework" && (h["fut"] == "next" || h["nav"] == "after") -> {
                val now = LocalDateTime.now()
                untis.slotsBetween(today, today.plusDays(7), locale).first?.firstOrNull { !it.cancelled && it.date.atTime(it.start).isAfter(now) }?.subject
            }
            else -> null
        }
    }
}
