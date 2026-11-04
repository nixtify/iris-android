package app.iris

import app.iris.skills.FuzzyTitle
import app.iris.skills.TrackerCommands
import app.iris.skills.TrackerRequest
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.time.LocalDate

class TrackerLogicTest : StringSpec({
    val today = LocalDate.of(2026, 11, 4)
    "behind questions in German and English" {
        TrackerCommands.parse("Welche Animes muss ich noch gucken?", "de", today) shouldBe TrackerRequest.Behind
        TrackerCommands.parse("Which anime am I behind on?", "en", today) shouldBe TrackerRequest.Behind
        TrackerCommands.parse("Bin ich bei einem Anime hinterher?", "de", today) shouldBe TrackerRequest.Behind
    }
    "airing today and tomorrow" {
        TrackerCommands.parse("Welche Animes kommen heute raus?", "de", today).shouldBeInstanceOf<TrackerRequest.Airing>()
        (TrackerCommands.parse("Which anime comes out tomorrow?", "en", today) as TrackerRequest.Airing).date shouldBe today.plusDays(1)
    }
    "next anime" {
        TrackerCommands.parse("Wann kommt der nächste Anime raus?", "de", today) shouldBe TrackerRequest.Next
    }
    "a specific title is picked out" {
        (TrackerCommands.parse("Wann kommt Attack on Titan raus?", "de", today) as TrackerRequest.Title).query shouldBe "Attack on Titan"
    }
    "unrelated questions are not anime questions" {
        TrackerCommands.parse("Wie wird das Wetter morgen?", "de", today) shouldBe null
    }
    "garbled speech still finds the title" {
        val titles = listOf("Attack on Titan", "Demon Slayer", "One Piece")
        FuzzyTitle.best("attack on diamond", titles) shouldBe "Attack on Titan"
        FuzzyTitle.best("demon slayers", titles) shouldBe "Demon Slayer"
        FuzzyTitle.best("completely different words here", titles) shouldBe null
    }
})
