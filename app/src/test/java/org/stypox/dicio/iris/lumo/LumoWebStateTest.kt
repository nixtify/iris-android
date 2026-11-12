package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.json.JSONObject

class LumoWebStateTest : StringSpec({
    "the observed guest access must not offer provider-disabled model selection" {
        val guest = LumoWebState.from(JSONObject("""{"status":"ready","model":"lumo-max","responseMode":"thinking","guest":true,"modelSelection":false,"responseSelection":false,"maxAvailability":"available"}"""))
        guest.model shouldBe "lumo-max"
        guest.permits("model", "lumo-lite") shouldBe false
        guest.permits("response", "fast") shouldBe false
    }
    "model availability distinguishes load from exhausted quota and never unlocks Max" {
        for (availability in listOf("unknown", "unavailable_high_load", "unavailable_limit_reached")) {
            val state = LumoWebState(ready = true, modelSelection = true, maxAvailability = availability)
            state.permits("model", "lumo-max") shouldBe false
            state.permits("model", "lumo-lite") shouldBe true
        }
    }
    "only the provider enabled Apertus model is selectable" {
        val state = LumoWebState(ready = true, modelSelection = true)
        state.permits("model", "apertus-15") shouldBe false
        state.copy(aperture = true).permits("model", "apertus-15") shouldBe true
        state.copy(aperture = true).permits("model", "lumo-preview") shouldBe false
    }
    "arbitrary method names or model strings cannot be passed through native settings" {
        val state = LumoWebState(ready = true, modelSelection = true, responseSelection = true, maxAvailability = "available")
        state.permits("script", "alert(1)") shouldBe false
        state.permits("model", "lumo-max');evil()") shouldBe false
        state.permits("response", "reasoning") shouldBe false
    }
    "a successful request is not confirmation of a model change" {
        val state = LumoWebState(ready = true, model = "lumo-max", responseMode = "thinking")
        state.confirms("model", "lumo-lite") shouldBe false
        state.confirms("response", "fast") shouldBe false
        state.copy(responseMode = "fast").confirms("response", "fast") shouldBe true
    }
    "a disconnected or loading page cannot confirm old state" {
        val state = LumoWebState(model = "lumo-max", modelSelection = true, responseSelection = true, maxAvailability = "available")
        state.permits("model", "lumo-max") shouldBe false
        state.confirms("model", "lumo-max") shouldBe false
    }
    "only known non-personal metadata enters native status" {
        val state = LumoWebState.from(JSONObject("""{"status":"ready","model":"private arbitrary string","responseMode":"secret","maxAvailability":"secret","cookies":"never copy","password":"never copy"}"""))
        state.model shouldBe ""
        state.responseMode shouldBe ""
        state.maxAvailability shouldBe "unknown"
        state.toString().contains("never copy") shouldBe false
    }
})
