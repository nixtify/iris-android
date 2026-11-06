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

    "the shapes are recognised" {
        TimetableQuery.parse("welche Stunde habe ich Montagmorgen", today, subjects)!!.kind shouldBe TimetableQuery.Kind.Part(true)
        TimetableQuery.parse("what lessons do I have on Monday afternoon", today, subjects)!!.kind shouldBe TimetableQuery.Kind.Part(false)
        TimetableQuery.parse("welche Stunde habe ich nach der großen Pause am Montag", today, subjects)!!.kind shouldBe TimetableQuery.Kind.AfterBreak(0, false)
        TimetableQuery.parse("an welchem Tag habe ich Langtag", today, subjects)!!.kind shouldBe TimetableQuery.Kind.LongestDay
        TimetableQuery.parse("what is my third lesson on Monday", today, subjects)!!.kind shouldBe TimetableQuery.Kind.Nth(3)
        TimetableQuery.parse("wann ist Montag Schluss", today, subjects)!!.kind shouldBe TimetableQuery.Kind.DayEnd
        TimetableQuery.parse("when do I have maths this week", today, subjects)!!.kind shouldBe TimetableQuery.Kind.SubjectDays("Mathematik")
        TimetableQuery.parse("wie wird das Wetter", today, subjects) shouldBe null
        TimetableQuery.parse("was ist meine nächste Stunde", today, subjects) shouldBe null
    }
    "answers come from the week, and keep the day's lessons for follow-ups" {
        val q = TimetableQuery.parse("welche Stunde habe ich Montag nach der großen Pause", today, subjects)!!
        val r = TimetableQuery.answer(q, week, today, true)
        r.text shouldContain "Physik"
        r.lessons.size shouldBe 8
        TimetableQuery.answer(TimetableQuery.parse("an welchem Tag habe ich Langtag", today, subjects)!!, week, today, true).text shouldContain "Montag"
        TimetableQuery.answer(TimetableQuery.parse("die dritte Stunde am Montag", today, subjects)!!, week, today, true).text shouldContain "Mathematik"
        TimetableQuery.answer(TimetableQuery.parse("wann ist Montag Schluss", today, subjects)!!, week, today, true).text shouldContain "15:30"
        TimetableQuery.answer(TimetableQuery.parse("wann habe ich Mathe", today, subjects)!!, week, today, true).text shouldContain "Mathematik"
    }
})
