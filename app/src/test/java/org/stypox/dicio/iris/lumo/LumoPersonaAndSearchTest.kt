package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import org.json.JSONObject
import org.stypox.dicio.iris.agent.PersonaDefaults
import org.stypox.dicio.iris.agent.Situation

class LumoPersonaAndSearchTest : StringSpec({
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
