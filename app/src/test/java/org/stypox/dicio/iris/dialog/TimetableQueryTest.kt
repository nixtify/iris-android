package org.stypox.dicio.iris.dialog

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.time.LocalDate
import java.time.LocalTime

class TimetableQueryTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)            // Thursday
    val mon = LocalDate.of(2026, 11, 9); val fri = LocalDate.of(2026, 11, 6)
    fun l(d: LocalDate, s: String, e: String, subj: String, room: String = "R1") = Slot(d, LocalTime.parse(s), LocalTime.parse(e), subj, room)
    val week = listOf(
        l(mon, "07:50", "08:35", "Geschichte"), l(mon, "08:40", "09:25", "Geschichte"), l(mon, "09:30", "10:15", "Mathematik"),
        l(mon, "10:45", "11:30", "Physik"), l(mon, "11:30", "12:15", "Physik"), l(mon, "12:20", "13:05", "Sport"), l(mon, "14:00", "14:45", "Englisch"), l(mon, "14:45", "15:30", "Englisch"),
        l(fri, "07:50", "08:35", "Biologie"), l(fri, "08:40", "09:25", "Erdkunde"), l(fri, "10:45", "11:30", "Mathematik"),
    )
    val subjects = week.map { it.subject }.distinct()

    "the network's heads become queries; only values are read from the sentence" {
        TimetableQuery.fromHeads(mapOf("tt" to "part_morning"), "welche Stunde habe ich Montagmorgen", today, subjects)!!.kind shouldBe TimetableQuery.Kind.Part(true)
        TimetableQuery.fromHeads(mapOf("tt" to "break", "brk" to "big", "rel" to "after"), "nach der großen Pause am Montag", today, subjects)!!.kind shouldBe TimetableQuery.Kind.AfterBreak(0, false)
        TimetableQuery.fromHeads(mapOf("tt" to "nth"), "what is my third lesson on Monday", today, subjects)!!.kind shouldBe TimetableQuery.Kind.Nth(3)
        TimetableQuery.fromHeads(mapOf("tt" to "subject_days"), "when do I have maths this week", today, subjects)!!.kind shouldBe TimetableQuery.Kind.SubjectDays("Mathematik")
        TimetableQuery.fromHeads(mapOf("tt" to "day_end"), "wann ist Montag Schluss", today, subjects)!!.day shouldBe mon
        TimetableQuery.fromHeads(mapOf("tt" to "nth"), "welche Stunde", today, subjects) shouldBe null          // no ordinal in the sentence: ask instead of guessing
        TimetableQuery.fromHeads(emptyMap(), "was ist meine nächste Stunde", today, subjects) shouldBe null
    }
    "answers come from the week, and keep the day's lessons for follow-ups" {
        val q = TimetableQuery.fromHeads(mapOf("tt" to "break", "brk" to "big", "rel" to "after"), "welche Stunde habe ich Montag nach der großen Pause", today, subjects)!!
        val r = TimetableQuery.answer(q, week, today, true)
        r.text shouldContain "Physik"
        r.lessons.size shouldBe 8
        TimetableQuery.answer(TimetableQuery.fromHeads(mapOf("tt" to "longest_day"), "an welchem Tag habe ich Langtag", today, subjects)!!, week, today, true).text shouldContain "Montag"
        TimetableQuery.answer(TimetableQuery.fromHeads(mapOf("tt" to "nth"), "die dritte Stunde am Montag", today, subjects)!!, week, today, true).text shouldContain "Mathematik"
        TimetableQuery.answer(TimetableQuery.fromHeads(mapOf("tt" to "day_end"), "wann ist Montag Schluss", today, subjects)!!, week, today, true).text shouldContain "15:30"
        TimetableQuery.answer(TimetableQuery.fromHeads(mapOf("tt" to "subject_days"), "wann habe ich Mathe", today, subjects)!!, week, today, true).text shouldContain "Mathematik"
    }
})
