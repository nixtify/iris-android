package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate

class NluCompositionTest : StringSpec({
    val today = LocalDate.of(2026, 11, 2)
    "place extraction preserves compound names while ending at the next clause" {
        for ((input, expected) in listOf(
            "Ich bin in Frankfurt an der Oder kannst du mir das Wetter morgen hier sagen" to "Frankfurt an der Oder",
            "I'm in Da Nang can you tell me the weather here tomorrow" to "Da Nang",
            "Ich bin in Frankfurt am Main wie wird morgen das Wetter hier" to "Frankfurt am Main",
            "In New York I am staying what will the weather be like tomorrow" to "New York"
        )) IntentRouter.route(input, "de", today)!!.place shouldBe expected
    }
    "unresolved references never reuse an earlier request's city implicitly" {
        IntentRouter.route("Ich bin in Köln wie wird das Wetter morgen hier", "de", today)!!.place shouldBe "Köln"
        IntentRouter.route("Wie wird das Wetter morgen hier", "de", today)!!.clarification shouldBe Clarification.PLACE_UNCLEAR
    }
    "an unresolved here question can be answered with a city and keeps tomorrow" {
        val before = IntentRouter.route("Wie wird das Wetter morgen hier", "de", today)!!
        val after = IntentRouter.followUp(before, "in Köln", "de", today)!!
        after.place shouldBe "Köln"
        after.date!!.date shouldBe today.plusDays(1)
        after.clarification shouldBe null
    }
    "conflicting bare locations cannot fall back to a default location" {
        IntentRouter.route("Wetter Köln oder Paris", "de", today)!!.clarification shouldBe Clarification.PLACE_UNCLEAR
    }
    "time alternatives ask and the reply keeps the requested date" {
        val before = IntentRouter.route("Wecker morgen um sieben oder siebzehn", "de", today)!!
        before.time shouldBe null
        before.clarification shouldBe Clarification.TIME
        val after = IntentRouter.followUp(before, "siebzehn Uhr", "de", today)!!
        after.time.toString() shouldBe "17:00"
        after.date!!.date shouldBe today.plusDays(1)
        after.clarification shouldBe null
    }
    "explicit duplicate clock times are not different alternatives" {
        TimeExtractor.extract(Normalizer.normalize("um sieben Uhr also 07:00")).time.toString() shouldBe "07:00"
    }
    "an invalid alternative does not make the first clock time executable" {
        val result = IntentRouter.route("Wecker um 07:00 oder 25:00", "de", today)!!
        result.time shouldBe null
        result.clarification shouldBe Clarification.INVALID_TIME
    }
    "unknown number spellings do not become a guessed executable clock time" {
        for (number in listOf("siebn", "seibzehn", "fuenfzenn")) {
            val result = IntentRouter.route("Wecker um $number", "de", today)!!
            result.time shouldBe null
            result.clarification shouldBe Clarification.TIME
        }
    }
    "a repeated first clock value cannot hide a third different alternative" {
        for (input in listOf("Wecker um sieben oder sieben oder siebzehn", "Wecker um 7:00 und 7:00 und 17:00")) {
            val result = IntentRouter.route(input, "de", today)!!
            result.time shouldBe null
            result.clarification shouldBe Clarification.TIME
        }
    }

})
