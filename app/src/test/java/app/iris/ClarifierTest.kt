package app.iris

import app.iris.assistant.Clarifier
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldBeNull
import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.Prediction
import java.time.LocalDate
import java.time.LocalTime

class ClarifierTest : StringSpec({
    fun p(s: String, v: Float) = Prediction(s, v)
    val day = LocalDate.of(2026, 11, 10)
    "the current ranking gives one to three general actions, without made-up times" {
        val raw = "stelle einen wackwb"
        val offers = Clarifier.offers(listOf(p("alarm_set", .43f), p("timer_set", .32f), p("time", .20f)), raw, true, today = day)
        offers.map { it.label } shouldBe listOf("alarm_set", "timer_set", "time")
        offers.all { it.text == raw && !it.display.any(Char::isDigit) } shouldBe true
        Clarifier.frame(offers[0]).routed!!.clarification shouldBe Clarification.TIME
        Clarifier.frame(offers[1]).routed!!.clarification shouldBe Clarification.DURATION
    }
    "choosing an alarm preserves the actual 05:45 the user supplied" {
        val offer = Clarifier.offers(listOf(p("alarm_set", .51f)), "Stelle einen Wackwb um 5:45", true, today = day).single()
        Clarifier.frame(offer).routed!!.time shouldBe LocalTime.of(5, 45)
        offer.display.contains("5:45") shouldBe false
    }
    "a real duration is preserved instead of an example preset" {
        val offer = Clarifier.offers(listOf(p("timer_set", .5f)), "Timer für eine Stunde und zwanzig Minuten", true).single()
        Clarifier.frame(offer).routed!!.duration!!.seconds shouldBe 4800L
    }
    "missing days are not multiplied into today and tomorrow options" {
        val offers = Clarifier.offers(listOf(p("school_room", .41f), p("school_timetable", .30f)), "Welcher Raum", true)
        offers.map { it.display } shouldBe listOf("Raum", "Stundenplan")
        offers.all { it.text == "Welcher Raum" } shouldBe true
    }
    "an unrelated weather tail is not offered after two strong school interpretations" {
        Clarifier.offers(listOf(p("school_next_lesson", .45f), p("school_timetable", .30f), p("weather", .22f)), "Zeig mal eine Stunde", true).map { it.label } shouldBe listOf("school_next_lesson", "school_timetable")
    }
    "a dominant none produces no fabricated recommendations" {
        Clarifier.offers(listOf(p("none", .8f), p("timer_set", .15f)), "unbekannt", true) shouldBe emptyList()
    }
    "tiny scores and internal dialogue operations are not displayed" {
        Clarifier.offers(listOf(p("none", .55f), p("smalltalk_help", .2f), p("op_repeat", .19f), p("weather", .06f)), "xyz", true) shouldBe emptyList()
    }
    "invalid probabilities do not become UI choices" {
        Clarifier.offers(listOf(p("alarm_set", Float.NaN), p("timer_set", Float.POSITIVE_INFINITY), p("time", -1f)), "xyz", true) shouldBe emptyList()
    }
    "candidates are ranked, distinct and capped at three" {
        Clarifier.offers(listOf(p("alarm_next", .12f), p("time", .26f), p("timer_set", .27f), p("alarm_set", .28f), p("alarm_set", .1f)), "stell", true).map { it.label } shouldBe listOf("alarm_set", "timer_set", "time")
    }
    "one plausible candidate remains one choice" { Clarifier.offers(listOf(p("weather", .4f)), "Wetter", true).size shouldBe 1 }
    "each offer batch has fresh tokens so an old tap cannot select a new request" {
        val scores = listOf(p("alarm_set", .4f))
        (Clarifier.offers(scores, "a", true).single().token == Clarifier.offers(scores, "b", true).single().token) shouldBe false
    }
    "model heads and relative dates stay attached to their original utterance" {
        val offer = Clarifier.offers(listOf(p("alarm_set", .5f)), "morgen um acht", true, heads = mapOf("src_date" to "utt"), today = day).single()
        Clarifier.frame(offer).routed!!.date!!.date shouldBe day.plusDays(1)
        offer.heads["src_date"] shouldBe "utt"
    }
    "an uncertain whole sentence is not used as a contact or a fact" {
        for (label in listOf("call", "navigation", "open_app", "memory_remember", "tasks_create")) {
            val offer = Clarifier.offers(listOf(p(label, .4f)), "komisches wort", true).single()
            Clarifier.frame(offer).slots.values.contains("komisches wort") shouldBe false
        }
    }
    "a clearly supplied contact is retained" {
        val offer = Clarifier.offers(listOf(p("call", .4f)), "Ruf Anna an", true).single()
        Clarifier.frame(offer).slots.getValue("person").lowercase() shouldBe "anna"
    }
    "a close runner-up asks before an action, a weak tail does not" {
        Clarifier.ambiguous(listOf(p("alarm_set", .59f), p("timer_set", .41f))) shouldBe true
        Clarifier.ambiguous(listOf(p("alarm_set", .8f), p("timer_set", .1f))) shouldBe false
    }
})
