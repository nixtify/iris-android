package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate

class NluGoldenTest : StringSpec({
    for (language in listOf("de", "en")) {
        val rows = checkNotNull(javaClass.classLoader.getResource("nlu/$language.tsv"))
            .readText().lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.toList()
        "$language corpus has at least 150 distinct utterances" {
            (rows.map { it.substringBefore('\t') }.toSet().size >= 150) shouldBe true
        }
        rows.forEachIndexed { index, row ->
            val fields = row.split('\t')
            "$language golden ${index + 1}: ${fields[0]}" {
                val result = IntentRouter.route(fields[0], language, LocalDate.of(2026, 11, 2))
                listOf(result?.kind?.name ?: "UNKNOWN", result?.place ?: "-", result?.date?.date?.toString() ?: "-",
                    result?.date?.period?.name ?: "-", result?.time?.toString() ?: "-",
                    result?.duration?.seconds?.toString() ?: "-", result?.clarification?.name ?: "-") shouldBe fields.drop(1)
            }
        }
    }
    "unsupported languages retain Dicio fallback" { IntentRouter.route("wetter in köln", "fr") shouldBe null }
    "weather advice is structured and preserves both requests" {
        val result = IntentRouter.route("Brauche ich eine Jacke oder einen Schirm morgen in Köln", "de")!!
        result.advice shouldBe setOf(WeatherAdvice.JACKET, WeatherAdvice.UMBRELLA)
        result.place shouldBe "Köln"
    }
    "clock times do not lose minutes to an earlier bare-hour match" {
        TimeExtractor.extract(Normalizer.normalize("um sieben Uhr dreißig")).time.toString() shouldBe "07:30"
    }
    "invalid hours and minutes cannot become an executable alarm" {
        listOf("25:30", "7:99", "13 pm").forEach {
            IntentRouter.route("set an alarm at $it", "en")!!.clarification shouldBe Clarification.INVALID_TIME
        }
    }
    "weekday resolution uses the injected reference date" {
        DateExtractor.extract("am montag", LocalDate.of(2026,11,2)).slot!!.date shouldBe LocalDate.of(2026,11,2)
        DateExtractor.extract("next monday", LocalDate.of(2026,11,2)).slot!!.date shouldBe LocalDate.of(2026,11,9)
    }
    "number words remain inside city names" { Normalizer.normalize("Einbeck") shouldBe "einbeck" }
    "compound durations sum units" {
        DurationExtractor.extract(Normalizer.normalize("one hour and five minutes"))!!.seconds shouldBe 3900
    }
    "a new explicit command interrupts a place clarification" {
        val previous = IntentRouter.route("Wetter morgen", "de")!!
        IntentRouter.followUp(previous, "Wie spät ist es", "de")!!.kind shouldBe IntentKind.TIME
    }
    "clarifications accept cities times and durations without another command word" {
        IntentRouter.followUp(IntentRouter.route("Wetter morgen", "de")!!, "New York", "de")!!.place shouldBe "New York"
        IntentRouter.followUp(IntentRouter.route("set an alarm", "en")!!, "7:30", "en")!!.time.toString() shouldBe "07:30"
        IntentRouter.followUp(IntentRouter.route("Timer", "de")!!, "zehn Minuten", "de")!!.duration!!.seconds shouldBe 600
    }
    "oversized date values are clarified instead of overflowing or silently clamping" {
        IntentRouter.route("weather in 9223372036854775807 days in London", "en")!!.clarification shouldBe Clarification.INVALID_DATE
    }
    "zero and oversized next-hour windows cannot produce an executable request" {
        listOf("0", "999999999999999999").forEach {
            IntentRouter.route("weather in the next $it hours in London", "en")!!.clarification shouldBe Clarification.INVALID_DATE
        }
    }
    "a later valid date cannot erase an invalid time window" {
        IntentRouter.route("weather tomorrow in the next 0 hours in London", "en")!!.clarification shouldBe Clarification.INVALID_DATE
    }
    "explicit weather hours survive slot extraction and cannot fall through to current weather" {
        val result = IntentRouter.route("Wetter morgen in Köln um 17 Uhr", "de", LocalDate.of(2026,11,2))!!
        result.place shouldBe "Köln"
        result.time.toString() shouldBe "17:00"
        result.date!!.date shouldBe LocalDate.of(2026,11,3)
        IntentRouter.route("Weather in London at 5 pm", "en")!!.date!!.period shouldBe Period.DAY
    }
    "an invalid requested weather hour is clarified" {
        IntentRouter.route("weather in London at 25:90", "en")!!.clarification shouldBe Clarification.INVALID_TIME
    }
    "a weather place follow-up preserves tomorrow and both advice flags" {
        val today = LocalDate.of(2026,11,2)
        val previous = IntentRouter.route("Brauche ich morgen eine Jacke oder einen Schirm", "de", today)!!
        val result = IntentRouter.followUp(previous, "Paris", "de", today)!!
        result.place shouldBe "Paris"
        result.date shouldBe previous.date
        result.advice shouldBe setOf(WeatherAdvice.JACKET, WeatherAdvice.UMBRELLA)
        result.clarification shouldBe null
    }
    "the requested dated alarm stays tomorrow at thirteen in both languages" {
        val today = LocalDate.of(2026,11,2)
        for ((lang, text) in listOf("de" to "Stelle einen Wecker für morgen um 13 Uhr", "en" to "Set an alarm for tomorrow at 1 pm")) {
            val result = IntentRouter.route(text,lang,today)!!
            result.kind shouldBe IntentKind.ALARM_SET
            result.date!!.date shouldBe today.plusDays(1)
            result.time.toString() shouldBe "13:00"
            result.clarification shouldBe null
        }
    }

})
