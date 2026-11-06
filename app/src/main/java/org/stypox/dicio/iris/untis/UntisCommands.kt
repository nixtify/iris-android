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
    private val room = nluRegex("\\b(?:welcher raum|welchen raum|in welchem raum|in welchen raum|wo muss ich hin|wohin muss ich|wo habe ich (?:als nächstes |gleich |jetzt |gerade )?unterricht|wo muss ich (?:[\\p{L}]+ ){0,3}hin|wo ich (?:[\\p{L}]+ ){0,3}hin muss|wohin ich (?:[\\p{L}]+ ){0,2}muss|(?:was|welcher|welches) ist (?:mein|der|unser|meine)? ?(?:nächste[rnm]?|aktuelle[rnm]?) raum|wie finde ich (?:den |meinen )?(?:nächsten |aktuellen )?raum|(?:nächste[rnm]?|aktuelle[rnm]?) raum|raum (?:für|der) (?:die )?nächste|which room|what room|which classroom|where (?:do i|should i|must i) (?:have to |need to )?go|where is my (?:next )?(?:class|lesson|room))\\b")
    private val nowWord = nluRegex("\\b(?:aktuell|aktuelle|aktuellen|jetzt|gerade|momentan|current|currently|now|right now)\\b")
    private val nextWord = nluRegex("\\b(?:next|nächste\\p{L}*)\\b")
    private val bareRoom = nluRegex("^(?:(?:show(?: me)?|where is|what is|what'?s) )?(?:my )?(?:next |current )?(?:room|classroom)$|^(?:show(?: me)? )?my next groom$|^(?:(?:zeig|zeige)(?: mir)? )?(?:mein(?:e[rmn]?)? )?(?:nächste[rnm]? |aktuelle[rnm]? )?raum$")
    private val germanRoom = nluRegex("\\b(?:wo (?:ist|liegt|befindet sich) (?:mein|der|unser) (?:nächste[rnm]? |aktuelle[rnm]? )?raum|wo (?:ist|findet) (?:meine?|die) nächste stunde|wo habe ich meine nächste stunde)\\b")
    private val nextLesson = nluRegex("\\b(?:next|current) (?:school )?(?:lesson|class)(?! (?:test|exam))\\b|\\bmy next hour\\b|\\bmy next timetable\\b|\\b(?:nächste[rnm]?|aktuelle[rnm]?) (?:stunde|unterrichtsstunde|schulstunde|lesson|class|unterricht)\\b|\\bwas habe ich (?:als nächstes|gleich|jetzt)\\b|\\bwelche stunde habe ich (?:als nächstes|gleich|jetzt)\\b")
    private val classTest = nluRegex("\\b(?:class tests?|school tests?|classroom tests?|next test)\\b")
    private val otherDomain = nluRegex("\\b(?:weather|wetter|rain|regen|timer|alarm|wecker|calendar|kalender|appointment|termin|anime|song|musik)\\b")
    private val otherwise = nluRegex("\\b(?:sonst|normalerweise|eigentlich|ursprünglich|ohne (?:den |die |das )?(?:ausflug|klausur|event|veranstaltung)|otherwise|would i have|instead|originally|normally|regular(?:ly)?)\\b")
    private val messages = nluRegex("\\b(?:schulnachricht|schulnachrichten|untis nachrichten|nachrichten von (?:der )?schule|school messages?|untis messages?|messages from (?:my )?school|last school message)\\b")
    private val homework = nluRegex("\\b(?:hausaufgabe|hausaufgaben|hausis|hausi|homework)\\b")
    private val exams = nluRegex("\\b(?:klausur|klausuren|klassenarbeit|klassenarbeiten|schulaufgabe|schulaufgaben|prüfung|prüfungen|exam|exams|examination|examinations)\\b|\\b(?:schreibe|schreiben|gibt es|habe ich).*\\b(?:test|tests|arbeit|arbeiten)\\b|\\b(?:tests|test) (?:diese|nächste|morgen|heute)")
    private val cancelled = nluRegex("\\b(?:ausfall|ausfälle|ausfaelle|entfall|entfällt|entfaellt|vertretung|vertretungen|schulfrei|unterrichtsfrei|substitution|substitutions|cancelled|canceled)\\b|\\bfällt.*aus\\b|\\bfallen.*aus\\b|\\bfaellt.*aus\\b|\\bis any lesson cancelled\\b|\\bschule (?:fällt|entfällt)\\b|\\b(?:habe ich|hab ich).*\\bfrei\\b.*\\b(?:schule|unterricht)\\b|\\b(?:schule|unterricht)\\b.*\\bfrei\\b")
    private val timetable = nluRegex("\\b(?:stundenplan|unterricht|schultag|schulstunde|schulstunden|timetable|lessons|school schedule)\\b|\\bschule\\b.*\\b(?:morgen|heute|übermorgen|montag|dienstag|mittwoch|donnerstag|freitag|woche)\\b|\\b(?:habe ich|hab ich|wann habe ich|what|when|do i have)\\b.*\\b(?:schule|school)\\b|\\bschool\\b.*\\b(?:tomorrow|today|monday|tuesday|wednesday|thursday|friday|week)\\b")

    fun parse(input: String, today: LocalDate = LocalDate.now(), schoolContext: Boolean = false): UntisRequest? {
        if (input.length > 250) return null
        val t = Normalizer.normalize(input).replace(nluRegex("\\btime table\\b"), "timetable")
        val date = DateExtractor.extract(t, today)
        val core = date.rest.replace(nluRegex("\\b(?:for|für|on|am)\\s*$"), "").trim()
        // Iris: asking about replaced lessons must still retain the extracted day or week.
        val alternatives = otherwise.containsMatchIn(t) && (timetable.containsMatchIn(t) || nluRegex("\\b(?:stunden?|lessons?|unterricht|classes)\\b").containsMatchIn(t))
        val roomQuery = room.containsMatchIn(core) || germanRoom.containsMatchIn(core) || bareRoom.matches(core) ||
            (schoolContext && core == "we have to go")
        val view = when {
            alternatives -> UntisView.TIMETABLE
            roomQuery -> UntisView.ROOM
            messages.containsMatchIn(t) -> UntisView.MESSAGES
            homework.containsMatchIn(t) -> UntisView.HOMEWORK
            exams.containsMatchIn(t) || classTest.containsMatchIn(t) -> UntisView.EXAMS
            cancelled.containsMatchIn(t) -> UntisView.CANCELLED
            nextLesson.containsMatchIn(core) && !otherDomain.containsMatchIn(t) -> UntisView.NEXT_LESSON
            timetable.containsMatchIn(t) -> UntisView.TIMETABLE
            else -> return null
        }
        if (view == UntisView.MESSAGES) return UntisRequest(view, today, today, false)
        if (date.invalid) return null
        // Iris: a direction question means the next lesson; bare "my room" may refer to the running one.
        val current = nowWord.containsMatchIn(core) || (view == UntisView.ROOM && !nextWord.containsMatchIn(core) &&
            (bareRoom.matches(core) || germanRoom.containsMatchIn(core)))
        val single = view == UntisView.EXAMS && nextWord.containsMatchIn(core)
        val slot = date.slot
        if (slot != null) {
            val span = if (slot.period == Period.WEEK) 7 else slot.days
            return UntisRequest(view, slot.date, slot.date.plusDays((span - 1).toLong().coerceIn(0, 13)), true, current = current, alternatives = alternatives, single = single)
        }
        return when (view) {
            UntisView.TIMETABLE -> UntisRequest(view, today, today, false, alternatives = alternatives)
            UntisView.CANCELLED -> UntisRequest(view, today, today.plusDays(4), false)
            UntisView.EXAMS -> UntisRequest(view, today, today.plusDays(30), false, single = single)
            UntisView.HOMEWORK -> UntisRequest(view, today, today.plusDays(14), false)
            UntisView.NEXT_LESSON, UntisView.ROOM -> UntisRequest(view, today, today.plusDays(7), false, current = current)
            UntisView.MESSAGES -> UntisRequest(view, today, today, false)
        }
    }

    /** Net-first: the network chose [view]; only the details (day, "now", "next exam") are read here. */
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
