package org.stypox.dicio.iris.calendar

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.alarm.ClockPlan
import java.time.*

class CalendarDraftTest : StringSpec({
    val today=LocalDate.of(2026,11,2)
    "German draft preserves title and explicit date time duration" {
        val d=CalendarDraft.parse("Erstelle mir einen Termin am Donnerstag um 18:30 für 90 Minuten mit dem Namen Training",today)
        d.date shouldBe LocalDate.of(2026,11,5);d.time shouldBe LocalTime.of(18,30);d.title shouldBe "Training";d.minutes shouldBe 90;d.invalid shouldBe false
    }
    "English draft has the same slots" {
        val d=CalendarDraft.parse("Create an appointment on Thursday at 18:30 for 90 minutes named Training",today)
        d.date shouldBe LocalDate.of(2026,11,5);d.time shouldBe LocalTime.of(18,30);d.title shouldBe "Training";d.minutes shouldBe 90;d.invalid shouldBe false
    }
    "date and time words in a title do not change the appointment" {
        val d=CalendarDraft.parse("Termin am Donnerstag um 18:30 namens Morgen um fünf",today)
        d.date shouldBe LocalDate.of(2026,11,5);d.time shouldBe LocalTime.of(18,30);d.title shouldBe "Morgen um fünf"
    }
    "missing date remains missing until an explicit follow-up" { CalendarDraft.parse("Termin um 18:30 namens Training",today).date shouldBe null }
    "zero duration or invalid time cannot become a writable draft" {
        CalendarDraft.parse("Termin morgen um 25:30 namens Training",today).invalid shouldBe true
        CalendarDraft.parse("Termin morgen um 18:30 für null Minuten namens Training",today).invalid shouldBe true
    }
    "Clock intents support next occurrence but never turn a one shot into a weekly alarm" {
        val now=ZonedDateTime.of(2026,11,2,12,0,0,0,ZoneId.of("Europe/Berlin"))
        ClockPlan.supported(today,LocalTime.of(13,0),now) shouldBe true
        ClockPlan.supported(today.plusDays(1),LocalTime.of(13,0),now) shouldBe false
        ClockPlan.supported(today.plusDays(1),LocalTime.of(13,0),now.plusHours(2)) shouldBe true
        ClockPlan.supported(today.minusDays(1),LocalTime.of(13,0),now) shouldBe false
    }
    "Clock intents refuse ambiguous daylight saving time" {
        val now=ZonedDateTime.of(2026,10,25,0,0,0,0,ZoneId.of("Europe/Berlin"))
        ClockPlan.supported(now.toLocalDate(),LocalTime.of(2,30),now) shouldBe false
    }
})
