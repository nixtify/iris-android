package app.iris

import app.iris.skills.FuzzyTitle
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.LocalDate

class TrackerLogicTest : StringSpec({
    val today = LocalDate.of(2026, 11, 4)
    "garbled speech still finds the title" {
        val titles = listOf("Attack on Titan", "Demon Slayer", "One Piece")
        FuzzyTitle.best("attack on diamond", titles) shouldBe "Attack on Titan"
        FuzzyTitle.best("demon slayers", titles) shouldBe "Demon Slayer"
        FuzzyTitle.best("completely different words here", titles) shouldBe null
    }
})
