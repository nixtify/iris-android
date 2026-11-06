package org.stypox.dicio.iris.dialog

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer

/** One lesson as the query engine needs it: no Android, no Untis classes. */
data class Slot(val date: LocalDate, val start: LocalTime, val end: LocalTime, val subject: String, val room: String = "", val teacher: String = "", val cancelled: Boolean = false)

/**
 * Questions about the timetable that go beyond "next lesson": a part of the day ("Monday morning"), the nth lesson, before/after a break
 * ("after the big break"), the first and last lesson of a day, the longest day, a subject's days, free periods. Pure: it works on a list of [Slot].
 * The result is again a list of lessons, so follow-ups ("and after that?", "which room?") continue from it.
 */
object TimetableQuery {
    sealed interface Kind {
        data class Part(val morning: Boolean) : Kind
        data class Nth(val n: Int) : Kind
        data object First : Kind
        data object Last : Kind
        data class AfterBreak(val which: Int, val before: Boolean) : Kind        // which: 0 = the big break, 1.. = the nth break of the day
        data object LongestDay : Kind
        data object ShortestDay : Kind
        data object DayStart : Kind
        data object DayEnd : Kind
        data class SubjectDays(val subject: String) : Kind
        data object FreePeriods : Kind
    }
    data class Query(val kind: Kind, val day: LocalDate?, val weekWide: Boolean)
    /** [focus] is the index in [lessons] of the lesson the answer is about (for "which room?"), or -1 for a whole list. */
    data class Result(val text: String, val lessons: List<Slot>, val focus: Int = -1)

    /** The same shape the school answers use, so follow-ups work on query results exactly like on a plain timetable. */
    fun toEntity(s: Slot, today: LocalDate, de: Boolean): Entity {
        val day = when (s.date) {
            today -> if (de) "heute" else "today"
            today.plusDays(1) -> if (de) "morgen" else "tomorrow"
            else -> s.date.dayOfWeek.getDisplayName(TextStyle.FULL, if (de) Locale.GERMAN else Locale.ENGLISH)
        }
        return Entity("lesson", s.subject, mapOf("spoken" to s.subject, "start" to s.start.toString(), "end" to s.end.toString(), "room" to s.room, "teacher" to s.teacher,
            "mark" to (if (s.cancelled) "CANCELLED" else "REGULAR"), "day" to day, "minutes" to java.time.Duration.between(s.start, s.end).toMinutes().toString(), "date" to s.date.toString()))
    }

    private val ord = mapOf("erste" to 1, "zweite" to 2, "dritte" to 3, "vierte" to 4, "fünfte" to 5, "sechste" to 6, "siebte" to 7, "achte" to 8, "neunte" to 9, "zehnte" to 10,
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5, "sixth" to 6, "seventh" to 7, "eighth" to 8)

    /** Null if the sentence is an ordinary timetable question the normal path answers. */
    fun parse(text: String, today: LocalDate, subjects: Collection<String> = emptyList()): Query? {
        val raw = text.lowercase()
        val n = Normalizer.normalize(text)
        val date = DateExtractor.extract(n, today).slot?.date
        val brk = Regex("(?iu)\\b(nach|vor|after|before)\\s+(?:der|dem|the)\\s+(große[nr]?|grossen?|lange[nr]?|erste[nr]?|zweite[nr]?|dritte[nr]?|mittags|big|long|first|second|third|lunch)?\\s*(?:pause|break|mittagspause|lunch break)").find(raw)
        if (brk != null) {
            val before = brk.groupValues[1] in setOf("vor", "before")
            val w = brk.groupValues[2]
            val which = when { w.startsWith("erste") || w == "first" -> 1; w.startsWith("zweite") || w == "second" -> 2; w.startsWith("dritte") || w == "third" -> 3; w.startsWith("mittag") || w == "lunch" -> -1; else -> 0 }
            return Query(Kind.AfterBreak(which, before), date, false)
        }
        if (Regex("(?iu)\\b(?:langtag|längste[nr]? tag|longest day|long day|meisten stunden|most lessons)\\b").containsMatchIn(raw)) return Query(Kind.LongestDay, null, true)
        if (Regex("(?iu)\\b(?:kürzeste[nr]? tag|shortest day|am wenigsten stunden|früh(?:esten)? schluss|earliest finish)\\b").containsMatchIn(raw)) return Query(Kind.ShortestDay, null, true)
        if (Regex("(?iu)\\b(?:freistunde|freistunden|springstunde|free period|free periods|gap lesson|zwischenstunde)\\b").containsMatchIn(raw)) return Query(Kind.FreePeriods, date, date == null)
        if (Regex("(?iu)\\b(?:schulschluss|schluss|feierabend|wann habe ich aus|wann endet|wann ist .* aus|finish|end of school|school ends|when do i finish|last lesson ends)\\b").containsMatchIn(raw)) return Query(Kind.DayEnd, date, false)
        if (Regex("(?iu)\\b(?:schulbeginn|wann fängt .* an|wann beginnt|wann geht .* los|when does school start|start of school|school starts|first lesson starts)\\b").containsMatchIn(raw)) return Query(Kind.DayStart, date, false)
        Regex("(?iu)\\b(?:die |der |the )?(${ord.keys.joinToString("|")})\\s+(?:stunde|lesson|class|period)\\b").find(raw)?.let { return Query(Kind.Nth(ord.getValue(it.groupValues[1])), date, false) }
        Regex("(?iu)\\b(?:stunde|lesson|class|period)\\s+(\\d{1,2})\\b").find(raw)?.let { return Query(Kind.Nth(it.groupValues[1].toInt()), date, false) }
        if (Regex("(?iu)\\b(?:letzte|last)\\s+(?:stunde|lesson|class|period)\\b|\\bals letztes\\b").containsMatchIn(raw)) return Query(Kind.Last, date, false)
        if (Regex("(?iu)\\b(?:als erstes|erste stunde|first lesson|first class|first period|als erste stunde)\\b").containsMatchIn(raw)) return Query(Kind.First, date, false)
        val part = Regex("(?iu)(?:\\b|(?<=\\p{L}))(morgens|vormittags?|früh|morning|nachmittags?|afternoon|abends?)\\b").find(raw)
        if (part != null && date != null) return Query(Kind.Part(!part.groupValues[1].startsWith("nach") && !part.groupValues[1].startsWith("after") && !part.groupValues[1].startsWith("abend")), date, false)
        // "Montagmorgen" / "Dienstagnachmittag" written together
        Regex("(?iu)(montag|dienstag|mittwoch|donnerstag|freitag|samstag)(morgen|vormittag|nachmittag)").find(raw)?.let {
            val d = DateExtractor.extract(Normalizer.normalize(it.groupValues[1]), today).slot?.date
            if (d != null) return Query(Kind.Part(it.groupValues[2] != "nachmittag"), d, false)
        }
        // "wann habe ich Mathe" / "when do I have maths this week"
        if (Regex("(?iu)\\b(?:wann|when|an welchen tagen|which days|wie oft|how often)\\b").containsMatchIn(raw)) {
            subjects.firstOrNull { s -> s.length >= 3 && raw.contains(s.lowercase().take(4)) }?.let { return Query(Kind.SubjectDays(it), date, date == null) }
        }
        return null
    }

    /** The week a question without a day is asked about: from [from] through the end of the next school week. */
    fun range(q: Query, today: LocalDate): Pair<LocalDate, LocalDate> = if (q.day != null) q.day to q.day else today to today.plusDays(13)

    fun answer(q: Query, all: List<Slot>, today: LocalDate, de: Boolean): Result {
        val lessons = all.filter { !it.cancelled || true }.sortedWith(compareBy({ it.date }, { it.start }))
        fun dayWord(d: LocalDate) = when (d) {
            today -> if (de) "heute" else "today"
            today.plusDays(1) -> if (de) "morgen" else "tomorrow"
            else -> d.dayOfWeek.getDisplayName(TextStyle.FULL, if (de) Locale.GERMAN else Locale.ENGLISH)
        }
        fun t(s: Slot) = "${s.start}–${s.end} ${s.subject}${if (s.room.isNotBlank()) (if (de) ", Raum " else ", room ") + s.room else ""}${if (s.cancelled) (if (de) " (Ausfall)" else " (cancelled)") else ""}"
        val day = q.day ?: lessons.firstOrNull { it.date >= today }?.date
        val dayLessons = lessons.filter { it.date == day }
        fun none() = Result(if (de) "Dafür finde ich keine Stunden${q.day?.let { " " + dayWord(it) } ?: ""}." else "I find no lessons${q.day?.let { " " + dayWord(it) } ?: ""} for that.", emptyList())
        return when (val k = q.kind) {
            is Kind.Part -> {
                val part = dayLessons.filter { if (k.morning) it.start < LocalTime.of(12, 0) else it.start >= LocalTime.of(12, 0) }
                if (part.isEmpty()) none() else Result((if (de) "${dayWord(day!!)} ${if (k.morning) "vormittags" else "nachmittags"}: " else "${dayWord(day!!)} ${if (k.morning) "in the morning" else "in the afternoon"}: ") + part.joinToString("; ") { t(it) }, part)
            }
            is Kind.Nth -> dayLessons.getOrNull(k.n - 1)?.let { Result((if (de) "Die ${k.n}. Stunde ${dayWord(day!!)}: " else "Lesson ${k.n} ${dayWord(day!!)}: ") + t(it), dayLessons, k.n - 1) } ?: none()
            Kind.First -> dayLessons.firstOrNull()?.let { Result((if (de) "Die erste Stunde ${dayWord(day!!)}: " else "First lesson ${dayWord(day!!)}: ") + t(it), dayLessons, 0) } ?: none()
            Kind.Last -> dayLessons.lastOrNull()?.let { Result((if (de) "Die letzte Stunde ${dayWord(day!!)}: " else "Last lesson ${dayWord(day!!)}: ") + t(it), dayLessons, dayLessons.lastIndex) } ?: none()
            Kind.DayStart -> dayLessons.firstOrNull()?.let { Result(if (de) "${dayWord(day!!)} fängt es um ${it.start} an (${it.subject})." else "${dayWord(day!!)} school starts at ${it.start} (${it.subject}).", dayLessons, 0) } ?: none()
            Kind.DayEnd -> dayLessons.lastOrNull()?.let { Result(if (de) "${dayWord(day!!)} ist um ${it.end} Schluss (${it.subject})." else "${dayWord(day!!)} school ends at ${it.end} (${it.subject}).", dayLessons, dayLessons.lastIndex) } ?: none()
            is Kind.AfterBreak -> {
                val gaps = dayLessons.zipWithNext().mapIndexedNotNull { i, (a, b) -> val m = java.time.Duration.between(a.end, b.start).toMinutes(); if (m >= 10) Triple(i, m, a to b) else null }
                val gap = when {
                    gaps.isEmpty() -> null
                    k.which == 0 -> (gaps.filter { it.third.first.end <= LocalTime.of(12, 0) }.ifEmpty { gaps }).maxByOrNull { it.second }
                    k.which == -1 -> gaps.filter { it.third.first.end >= LocalTime.of(12, 0) }.maxByOrNull { it.second }
                    else -> gaps.getOrNull(k.which - 1)
                }
                if (gap == null) Result(if (de) "Ich finde ${dayWord(day ?: today)} keine solche Pause." else "I find no such break ${dayWord(day ?: today)}.", emptyList())
                else {
                    val l = if (k.before) gap.third.first else gap.third.second
                    Result((if (de) "${if (k.before) "Vor" else "Nach"} der Pause (${gap.third.first.end}–${gap.third.second.start}, ${gap.second} min) ${dayWord(day ?: today)}: " else "${if (k.before) "Before" else "After"} the break (${gap.third.first.end}–${gap.third.second.start}, ${gap.second} min) ${dayWord(day ?: today)}: ") + t(l), dayLessons, dayLessons.indexOf(l))
                }
            }
            Kind.LongestDay, Kind.ShortestDay -> {
                val byDay = lessons.filter { it.date >= today }.groupBy { it.date }.filter { it.value.isNotEmpty() && it.key.dayOfWeek != DayOfWeek.SATURDAY && it.key.dayOfWeek != DayOfWeek.SUNDAY }
                val pick = if (k == Kind.LongestDay) byDay.maxWithOrNull(compareBy({ it.value.maxOf { l -> l.end } }, { it.value.size })) else byDay.minWithOrNull(compareBy({ it.value.maxOf { l -> l.end } }, { it.value.size }))
                if (pick == null) none() else Result(if (de) "${if (k == Kind.LongestDay) "Dein längster Tag" else "Dein kürzester Tag"} ist ${dayWord(pick.key)}: ${pick.value.size} Stunden, bis ${pick.value.maxOf { it.end }}." else "${if (k == Kind.LongestDay) "Your longest day" else "Your shortest day"} is ${dayWord(pick.key)}: ${pick.value.size} lessons, until ${pick.value.maxOf { it.end }}.", pick.value)
            }
            is Kind.SubjectDays -> {
                val hits = lessons.filter { it.date >= today && it.subject.lowercase().contains(k.subject.lowercase().take(4)) }
                if (hits.isEmpty()) Result(if (de) "${k.subject} finde ich in den nächsten Tagen nicht." else "I do not find ${k.subject} in the next days.", emptyList())
                else Result((if (de) "${k.subject}: " else "${k.subject}: ") + hits.joinToString("; ") { "${dayWord(it.date)} ${it.start}" }, hits)
            }
            Kind.FreePeriods -> {
                val frees = dayLessons.zipWithNext().mapNotNull { (a, b) -> val m = java.time.Duration.between(a.end, b.start).toMinutes(); if (m >= 40) Triple(a.end, b.start, m) else null }
                if (frees.isEmpty()) Result(if (de) "${dayWord(day ?: today)} hast du keine Freistunde." else "You have no free period ${dayWord(day ?: today)}.", dayLessons)
                else Result((if (de) "Freistunde ${dayWord(day ?: today)}: " else "Free period ${dayWord(day ?: today)}: ") + frees.joinToString("; ") { "${it.first}–${it.second}" }, dayLessons)
            }
        }
    }
}
