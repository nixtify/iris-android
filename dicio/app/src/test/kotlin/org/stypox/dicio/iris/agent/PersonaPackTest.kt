package org.stypox.dicio.iris.agent

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.random.Random

private val VALID = """
{"format":"iris-persona-2","name":"Frecher Kumpel","description":"x",
 "blocks":{"opener":["Na gut.","Bitte sehr."],"closer":["Gern geschehen."]},
 "responses":{
  "weather":["{opener} In {city} gibt es {description}, {temp} Grad. {closer}"],
  "time":["Es ist {time} Uhr."],
  "alarm_set":["Wecker {time}, Status {status}."],
  "flashlight_on":["Es werde Licht."]}}
"""

private fun ok(raw: String) = (PersonaPack.parse(raw) as PersonaPack.Parsed.Ok).pack
private fun problems(raw: String) = (PersonaPack.parse(raw) as PersonaPack.Parsed.Invalid).problems.joinToString("\n")

class PersonaPackTest : StringSpec({
    "valid pack renders real values into templates and blocks" {
        val p = ok(VALID)
        val out = p.render(Situation.WEATHER, mapOf("city" to "Köln", "temp" to "12", "description" to "leichter regen"), Random(3))!!
        out shouldContain "In Köln gibt es leichter regen, 12 Grad."
        (out.startsWith("Na gut.") || out.startsWith("Bitte sehr.")) shouldBe true
        out.endsWith("Gern geschehen.") shouldBe true
    }
    "chat AI wrapping with fences and text is tolerated" {
        ok("Hier ist deine Datei:\n```json\n$VALID\n```\nViel Spaß!").name shouldBe "Frecher Kumpel"
    }
    "missing required slot values give no sentence, so Dicio's own text is spoken" {
        ok(VALID).render(Situation.WEATHER, mapOf("city" to "Köln")) shouldBe null
        ok(VALID).render(Situation.MEDIA, emptyMap()) shouldBe null
    }
    "templates may not contain digits" {
        problems(VALID.replace("Es werde Licht.", "Licht an um 5.")) shouldContain "Ziffer"
    }
    "templates must keep the required values" {
        problems(VALID.replace("Es ist {time} Uhr.", "Es ist spät.")) shouldContain "Pflichtwerte"
    }
    "unknown slots, blocks and situations are rejected with a helpful message" {
        problems(VALID.replace("{time}", "{zeit}")) shouldContain "unbekannte Platzhalter"
        problems(VALID.replace("{closer}", "{nothing}")) shouldContain "unbekannte Platzhalter"
        problems(VALID.replace("\"time\":", "\"uhrzeit\":")) shouldContain "Unbekannte Situation"
    }
    "wrong format, broken json and oversize are rejected" {
        problems(VALID.replace("iris-persona-2", "x")) shouldContain "format"
        problems("{kaputt}") shouldContain "fehlerhaft"
        problems("nur Text") shouldContain "Kein JSON"
        problems(VALID.replace("Es ist {time} Uhr.", "{time} " + "a".repeat(250))) shouldContain "200"
    }
    "blocks cannot hide placeholders or digits" {
        problems(VALID.replace("Gern geschehen.", "{city}")) shouldContain "Platzhalter"
        problems(VALID.replace("Gern geschehen.", "Zehn nach 3")) shouldContain "Ziffer"
    }
    "round trip through json keeps the pack" {
        val p = ok(VALID)
        ok(p.toJson().toString()).responses.keys shouldBe p.responses.keys
    }
    "routing default packs validate in both languages and preserve forecast slots" {
        for (language in listOf("de", "en")) {
            val defaults = PersonaDefaults.pack(language)
            (PersonaPack.parse(defaults.toJson().toString()) is PersonaPack.Parsed.Ok) shouldBe true
            defaults.render(Situation.FORECAST_UNAVAILABLE, mapOf("city" to "Köln")) shouldBe null
            defaults.render(Situation.FORECAST_UNAVAILABLE, mapOf("city" to "Köln", "period" to "morgen"))!! shouldContain "Köln"
        }
    }
    "imported weather and dated alarms cannot omit real place period date or confirmation" {
        for (language in listOf("de", "en")) {
            val p = PersonaDefaults.pack(language)
            val weather = mapOf("city" to "Paris", "period" to "morgen", "temperature" to "6 – 16 °C", "condition" to "", "advice" to "")
            val alarm = mapOf("date" to "2026-11-03", "time" to "13:00", "status" to "an Android übergeben")
            for (required in Situation.WEATHER_IMPORTED.required) p.render(Situation.WEATHER_IMPORTED, weather - required) shouldBe null
            for (required in Situation.ALARM_DATED_SET.required) p.render(Situation.ALARM_DATED_SET, alarm - required) shouldBe null
            p.render(Situation.WEATHER_IMPORTED, weather)!! shouldContain "Paris"
            p.render(Situation.ALARM_DATED_SET, alarm)!! shouldContain "an Android übergeben"
        }
    }
    "a custom imported forecast template must retain its period" {
        val pack = PersonaDefaults.pack("de").toJson().toString()
        problems(pack.replace("{period}", "irgendwann")) shouldContain "Pflichtwerte"
    }

})
