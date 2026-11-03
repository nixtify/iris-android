package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.json.JSONObject

class LumoPlannerTest : StringSpec({
    val capabilities = listOf(LumoCapability("weather", "Weather", "Wetter morgen in Paris"))
    "a real tool proposal is returned once without any execution inside the model layer" {
        var calls = 0
        val result = LumoPlanner.plan("Wetter morgen in Paris", "de", capabilities, null) { _, id ->
            calls++; JSONObject().put("request", id).put("type", "tool").put("skill", "weather").put("command", "Wetter morgen in Paris").toString()
        }
        calls shouldBe 1
        result shouldBe LumoReply.Tool("weather", "Wetter morgen in Paris")
    }
    "one format repair can recover prose without executing the first response" {
        var calls = 0; val ids = mutableSetOf<String>()
        val result = LumoPlanner.plan("Wetter morgen in Paris", "de", capabilities, null) { _, id ->
            ids.add(id); calls++
            if (calls == 1) "I cannot access Android directly."
            else JSONObject().put("request", id).put("type", "tool").put("skill", "weather").put("command", "Wetter morgen in Paris").toString()
        }
        calls shouldBe 2; ids.size shouldBe 2
        result shouldBe LumoReply.Tool("weather", "Wetter morgen in Paris")
    }
    "a repeated formatting failure stops after two requests" {
        var calls = 0
        shouldThrow<LumoProtocolException> { LumoPlanner.plan("Hallo", "de", capabilities, null) { _, _ -> calls++; "Not JSON" } }
        calls shouldBe 2
    }
    "a disabled function is rejected immediately without a repair" {
        var calls = 0
        shouldThrow<LumoProtocolException> { LumoPlanner.plan("Wetter", "de", capabilities, null) { _, id ->
            calls++; JSONObject().put("request", id).put("type", "tool").put("skill", "shell").put("command", "run").toString()
        } }
        calls shouldBe 1
    }
    "a stale response identity is never repaired or executed" {
        var calls = 0
        shouldThrow<LumoProtocolException> { LumoPlanner.plan("Wetter", "de", capabilities, null) { _, _ ->
            calls++; JSONObject().put("request", "stale").put("type", "tool").put("skill", "weather").put("command", "Wetter Paris").toString()
        } }
        calls shouldBe 1
    }
    "native clarification has no invented phone values or freeform completion text" {
        LumoPlanner.plan("Stelle einen Wecker", "de", capabilities, null) { _, id -> JSONObject().put("request", id).put("type", "ask").put("slot", "time").toString() } shouldBe LumoReply.Ask(LumoSlot.TIME)
    }
})
