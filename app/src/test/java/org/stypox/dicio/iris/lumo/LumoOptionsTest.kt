package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.assertions.throwables.shouldThrow

class LumoOptionsTest : StringSpec({
    "presets round trip model and response choices" {
        LumoOptions.presets.forEachIndexed { i,c -> LumoOptions.preset(c.model,c.response) shouldBe i }
        LumoOptions.preset("lumo-lite","thinking") shouldBe -1
        shouldThrow<IllegalArgumentException> { LumoChoice("invented-model","fast") }
        shouldThrow<IllegalArgumentException> { LumoChoice("lumo-lite","invented-mode") }
        LumoOptions.selectableModels.contains("lumo-preview") shouldBe false
    }
    "confirmation is live and requires both model and response, not a past successful selection" {
        val state=LumoWebState(ready=true,model="lumo-max",responseMode="thinking")
        LumoOptions.confirmed("lumo-max","thinking",true,state) shouldBe true
        LumoOptions.confirmed("lumo-max","thinking",false,state) shouldBe false
        LumoOptions.confirmed("lumo-lite","thinking",true,state) shouldBe false
        LumoOptions.confirmed("lumo-max","fast",true,state) shouldBe false
        LumoOptions.confirmed("lumo-max","thinking",true,state.copy(ready=false)) shouldBe false
    }
    "opening and closing a page cannot overwrite an unapplied saved preset" {
        LumoSelectionChange.rememberFromWeb("lumo-max" to "thinking","lumo-lite" to "fast","lumo-lite" to "fast") shouldBe false
        LumoSelectionChange.rememberFromWeb("lumo-max" to "thinking","lumo-lite" to "fast","apertus-15" to "fast") shouldBe true
        LumoSelectionChange.rememberFromWeb("" to "",null,"lumo-lite" to "fast") shouldBe true
        LumoSelectionChange.rememberFromWeb("lumo-max" to "thinking",null,"lumo-lite" to "fast") shouldBe false
    }
})
