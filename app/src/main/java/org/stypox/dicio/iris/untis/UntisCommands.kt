package org.stypox.dicio.iris.untis

import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.nluRegex
import java.time.LocalDate

enum class UntisView { TIMETABLE, CANCELLED, EXAMS, HOMEWORK, MESSAGES, ROOM, NEXT_LESSON }
/** [explicit] = the user named a day or period; otherwise a sensible default range is used. */
data class UntisRequest(val view: UntisView, val from: LocalDate, val to: LocalDate, val explicit: Boolean, val current: Boolean = false, val alternatives: Boolean = false, val asOf: java.time.LocalDateTime? = null, val subjectHint: String? = null, val afterSubject: String? = null, val single: Boolean = false)

object UntisCommands {
    private val nowWord = nluRegex("\\b(?:aktuell|aktuelle|aktuellen|jetzt|gerade|momentan|current|currently|now|right now)\\b")
    private val nextWord = nluRegex("\\b(?:next|nächste\\p{L}*)\\b")

    /** The network chose [view]; only the details (day, "now", "next exam") are read here. */
    fun forView(view: UntisView, input: String, today: LocalDate = LocalDate.now()): UntisRequest {
        val t = Normalizer.normalize(input).replace(nluRegex("\\btime table\\b"), "timetable")
        if (view == UntisView.MESSAGES) return UntisRequest(view, today, today, false)
        val date = DateExtractor.extract(t, today)
        val core = date.rest
        val current = nowWord.containsMatchIn(core)
        val single = view == UntisView.EXAMS && nextWord.containsMatchIn(core)
        val slot = date.slot
        if (slot != null && !date.invalid) {
            val span = if (slot.period == Period.WEEK) 7 else slot.days
            return UntisRequest(view, slot.date, slot.date.plusDays((span - 1).toLong().coerceIn(0, 13)), true, current = current, single = single)
        }
        return when (view) {
            UntisView.TIMETABLE -> UntisRequest(view, today, today, false)
            UntisView.CANCELLED -> UntisRequest(view, today, today.plusDays(4), false)
            UntisView.EXAMS -> UntisRequest(view, today, today.plusDays(30), false, single = single)
            UntisView.HOMEWORK -> UntisRequest(view, today, today.plusDays(14), false)
            UntisView.NEXT_LESSON, UntisView.ROOM -> UntisRequest(view, today, today.plusDays(7), false, current = current)
            UntisView.MESSAGES -> UntisRequest(view, today, today, false)
        }
    }
}
