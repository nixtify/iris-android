package org.stypox.dicio.iris.memory

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SharedTurnsTest : StringSpec({
    beforeTest { SharedTurns.clear() }
    "turns expire, are bounded and keep the route" {
        SharedTurns.add(TurnRoute.LOCAL, "spiele Atemlos", "Anfrage übergeben", now = 0)
        SharedTurns.lastRoute(now = 1000) shouldBe TurnRoute.LOCAL
        SharedTurns.lastRoute(now = SharedTurns.MAX_AGE_MS + 1) shouldBe null
        repeat(10) { SharedTurns.add(TurnRoute.CLOUD, "u$it", "r$it", now = 5) }
        SharedTurns.recent(now = 6).size shouldBe SharedTurns.MAX_TURNS
        SharedTurns.lastRoute(now = 6) shouldBe TurnRoute.CLOUD
    }
    "long texts are shortened" {
        SharedTurns.add(TurnRoute.LOCAL, "x".repeat(1000), "y".repeat(1000), now = 0)
        SharedTurns.recent(now = 1).single().user.length shouldBe SharedTurns.MAX_TEXT
    }
})
