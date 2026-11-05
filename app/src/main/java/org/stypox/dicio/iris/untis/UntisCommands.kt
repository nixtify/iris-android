package org.stypox.dicio.iris.untis

import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.Period
import org.stypox.dicio.iris.nlu.nluRegex
import java.time.LocalDate

enum class UntisView { TIMETABLE, CANCELLED, EXAMS, HOMEWORK, MESSAGES, ROOM }
/** [explicit] = the user named a day or period; otherwise a sensible default range is used. */
data class UntisRequest(val view: UntisView, val from: LocalDate, val to: LocalDate, val explicit: Boolean, val current: Boolean = false, val alternatives: Boolean = false)

object UntisCommands {
    private val room = nluRegex("\\b(?:welcher raum|welchen raum|in welchem raum|in welchen raum|wo muss ich hin|wohin muss ich|wo habe ich (?:als nächstes |gleich |jetzt |gerade )?unterricht|raum (?:für|der) (?:die )?nächste|which room|what room|which classroom|where (?:do i|should i|must i) (?:have to |need to )?go|where is my (?:next )?(?:class|lesson|room))\\b")
    private val nowWord = nluRegex("\\b(?:aktuell|aktuelle|aktuellen|jetzt|gerade|momentan|current|currently|now|right now)\\b")
    private val otherwise = nluRegex("\\b(?:sonst|normalerweise|eigentlich|ursprünglich|ohne (?:den |die |das )?(?:ausflug|klausur|event|veranstaltung)|otherwise|would i have|instead|originally|normally|regular(?:ly)?)\\b")
    private val messages = nluRegex("\\b(?:schulnachricht|schulnachrichten|untis nachrichten|nachrichten von (?:der )?schule|school messages?|untis messages?|messages from (?:my )?school|last school message)\\b")
    private val homework = nluRegex("\\b(?:hausaufgabe|hausaufgaben|hausis|hausi|homework)\\b")
    private val exams = nluRegex("\\b(?:klausur|klausuren|klassenarbeit|klassenarbeiten|schulaufgabe|schulaufgaben|prüfung|prüfungen|exam|exams|examination|examinations)\\b|\\b(?:schreibe|schreiben|gibt es|habe ich).*\\b(?:test|tests|arbeit|arbeiten)\\b|\\b(?:tests|test) (?:diese|nächste|morgen|heute)")
    private val cancelled = nluRegex("\\b(?:ausfall|ausfälle|ausfaelle|entfall|entfällt|entfaellt|vertretung|vertretungen|schulfrei|unterrichtsfrei|substitution|substitutions|cancelled|canceled)\\b|\\bfällt.*aus\\b|\\bfallen.*aus\\b|\\bfaellt.*aus\\b|\\bis any lesson cancelled\\b|\\bschule (?:fällt|entfällt)\\b|\\b(?:habe ich|hab ich).*\\bfrei\\b.*\\b(?:schule|unterricht)\\b|\\b(?:schule|unterricht)\\b.*\\bfrei\\b")
    private val timetable = nluRegex("\\b(?:stundenplan|unterricht|schultag|schulstunde|schulstunden|timetable|lessons|school schedule)\\b|\\bschule\\b.*\\b(?:morgen|heute|übermorgen|montag|dienstag|mittwoch|donnerstag|freitag|woche)\\b|\\b(?:habe ich|hab ich|wann habe ich|what|when|do i have)\\b.*\\b(?:schule|school)\\b|\\bschool\\b.*\\b(?:tomorrow|today|monday|tuesday|wednesday|thursday|friday|week)\\b")

    fun parse(input: String, today: LocalDate = LocalDate.now()): UntisRequest? {
        if (input.length > 140) return null
        val t = Normalizer.normalize(input)
        // Iris: asking about replaced lessons must still retain the extracted day or week.
        val alternatives = otherwise.containsMatchIn(t) && (timetable.containsMatchIn(t) || nluRegex("\\b(?:stunden?|lessons?|unterricht|classes)\\b").containsMatchIn(t))
        if (room.containsMatchIn(t)) return UntisRequest(UntisView.ROOM, today, today, false, current = nowWord.containsMatchIn(t))
        val view = when {
            alternatives -> UntisView.TIMETABLE
            messages.containsMatchIn(t) -> UntisView.MESSAGES
            homework.containsMatchIn(t) -> UntisView.HOMEWORK
            exams.containsMatchIn(t) -> UntisView.EXAMS
            cancelled.containsMatchIn(t) -> UntisView.CANCELLED
            timetable.containsMatchIn(t) -> UntisView.TIMETABLE
            else -> return null
        }
        if (view == UntisView.MESSAGES) return UntisRequest(view, today, today, false)
        val date = DateExtractor.extract(t, today)
        if (date.invalid) return null
        val slot = date.slot
        if (slot != null) {
            val span = if (slot.period == Period.WEEK) 7 else slot.days
            return UntisRequest(view, slot.date, slot.date.plusDays((span - 1).toLong().coerceIn(0, 13)), true, alternatives = alternatives)
        }
        return when (view) {
            UntisView.TIMETABLE -> UntisRequest(view, today, today, false, alternatives = alternatives)
            UntisView.CANCELLED -> UntisRequest(view, today, today.plusDays(4), false)
            UntisView.EXAMS -> UntisRequest(view, today, today.plusDays(30), false)
            UntisView.HOMEWORK -> UntisRequest(view, today, today.plusDays(14), false)
            UntisView.MESSAGES, UntisView.ROOM -> UntisRequest(view, today, today, false)
        }
    }
}
