package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LumoTimingsTest : StringSpec({
    "unmeasured values are not shown and carry no content" {
        LumoTimings().measured shouldBe false
        LumoTimings().summary() shouldBe ""
        val t = LumoTimings(prepareMs = 5300, sendMs = 120, answerMs = 2400)
        t.measured shouldBe true
        t.summary() shouldBe "prepare 5300 ms, send 120 ms, answer 2400 ms"
    }
})
