package org.stypox.dicio.iris.calendar

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.LocalTime

/** The title of an appointment said in one sentence, without "mit dem Titel". */
class CalendarDraftTest : StringSpec({
    val today = LocalDate.of(2026, 11, 10)

    "the title is what is left of the sentence" {
        val d = CalendarDraft.parse("Trag morgen um 15 Uhr Friseur in den Kalender ein", today)
        d.title shouldBe "Friseur"
        d.date shouldBe today.plusDays(1)
        d.time shouldBe LocalTime.of(15, 0)
    }
    "a title after \"mit dem Titel\" still wins" {
        CalendarDraft.parse("Erstelle einen Termin morgen um 18 Uhr mit dem Titel Elternabend", today).title shouldBe "Elternabend"
    }
    "no title is asked for" { CalendarDraft.parse("Erstelle einen Termin morgen um 15 Uhr", today).title.shouldBeNull() }
    "an English title" { CalendarDraft.parse("Add dentist to my calendar tomorrow at 3 pm", today).title shouldBe "Dentist" }
})
