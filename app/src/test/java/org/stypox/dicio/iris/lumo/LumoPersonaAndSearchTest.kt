package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation

class LumoPersonaAndSearchTest : StringSpec({
    val caps = listOf(LumoCapability("weather", "Weather", "Wie wird das Wetter morgen in Paris?"))

    "the rules describe one assistant called Iris and no provider speaks for itself" {
        val full = LumoPromptTemplates.prompt("Wie geht es dir?", "r1", "de", caps, null, persona = "Sei ein souveräner Sekretär")
        full shouldNotContain "You are Lumo"
        full shouldContain "speak AS Iris"
        full shouldContain "Never start a reply with a product or provider name"
        full shouldContain "\"persona_style\":\"Sei ein souveräner Sekretär\""
        // transparency stays: the truthful answer to "which AI is behind Iris" is allowed
        full shouldContain "online AI service chosen by the user in Iris settings"
        full shouldNotContain "Lumo by Proton"
    }

    "compact follow-up requests carry the persona so a style change applies without new rules" {
        val c = LumoPromptTemplates.compact("Hallo", "r2", "de", caps, null, persona = "Sei frech, aber nie verletzend")
        JSONObject(c.substringAfter("CURRENT_INPUT:\n")).getString("persona_style") shouldBe "Sei frech, aber nie verletzend"
        LumoPromptTemplates.compact("Hallo", "r3", "de", caps, null).contains("persona_style") shouldBe false
    }

    "current-information questions are marked so the model may only answer from real sources" {
        val c = LumoPromptTemplates.compact("Was gibt es Neues zum Sturm?", "r4", "de", caps, null, currentInfo = true)
        JSONObject(c.substringAfter("CURRENT_INPUT:\n")).getBoolean("needs_current_info") shouldBe true
        LumoPromptTemplates.prompt("x", "r5", "de", caps, null, currentInfo = true) shouldContain "cannot verify current news"
        LumoPromptTemplates.compact("Hallo", "r6", "de", caps, null).contains("needs_current_info") shouldBe false
    }

    "the storm question is general current research, not weather and not a phone function" {
        LumoClaims.needsCurrentInfo("Welche aktuellen Meldungen gibt es über den Sturm in Amerika?") shouldBe true
        LumoClaims.requiresTool("Welche aktuellen Meldungen gibt es über den Sturm in Amerika?") shouldBe false
        LumoClaims.needsCurrentInfo("What are the latest news about the storm in America?") shouldBe true
        LumoClaims.needsCurrentInfo("Welche Nachrichten gibt es heute?") shouldBe true
        LumoClaims.needsCurrentInfo("Was gibt es Neues in Berlin?") shouldBe true
    }

    "weather, phone data and plain explanations are not current research" {
        LumoClaims.needsCurrentInfo("Wetter morgen in Paris") shouldBe false
        LumoClaims.needsCurrentInfo("Wie ist das aktuelle Wetter in Köln?") shouldBe false
        LumoClaims.needsCurrentInfo("Welche Benachrichtigungen habe ich?") shouldBe false
        LumoClaims.needsCurrentInfo("Welche Meldungen habe ich auf meinem Handy?") shouldBe false
        LumoClaims.needsCurrentInfo("Erkläre mir wie ein Sturm entsteht") shouldBe false
        LumoClaims.needsCurrentInfo("Wie spät ist es aktuell?") shouldBe false
        LumoClaims.needsCurrentInfo("Wie geht es dir?") shouldBe false
    }

    "spoken defaults for cloud confirmations and failures carry no provider prefix" {
        for (lang in listOf("de", "en")) {
            val pack = PersonaDefaults.pack(lang)
            val confirm = pack.render(Situation.LUMO_CONFIRM, mapOf("command" to "Stelle einen Wecker"))!!
            confirm shouldNotContain "Lumo"
            val failed = pack.render(Situation.LUMO_FAILED, mapOf("reason" to "Die Online-KI hat nicht rechtzeitig geantwortet."))!!
            failed shouldBe "Die Online-KI hat nicht rechtzeitig geantwortet."
            failed.startsWith("Lumo") shouldBe false
        }
    }

    "the web client exposes web search as a capability, never as a standing preference" {
        LumoWebState.from(JSONObject("{\"status\":\"ready\",\"webSearch\":true}")).search shouldBe true
        LumoWebState.from(JSONObject("{\"status\":\"ready\"}")).search shouldBe false
    }
})
