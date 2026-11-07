package app.iris

import app.iris.skills.AppMatch
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class AppMatchTest : StringSpec({
    val apps = listOf("Bitwarden", "AniSync", "AntennaPod", "Arcticons", "Auditor", "Audile", "Aves Libre", "AccuBattery", "Camera", "Spotify", "Kiyori", "Komikku", "Maps")
    "speech-recogniser garbles of app names find the app" {
        AppMatch.best("Bitte Worden", apps) shouldBe "Bitwarden"
        AppMatch.best("Honey Zink", apps) shouldBe "AniSync"
        AppMatch.best("Antenopot", apps) shouldBe "AntennaPod"
        AppMatch.best("Articonf", apps) shouldBe "Arcticons"
        AppMatch.best("Eves Libre", apps) shouldBe "Aves Libre"
        AppMatch.best("Akku Battery", apps) shouldBe "AccuBattery"
        AppMatch.best("Open Komi Ku".removePrefix("Open "), apps) shouldBe "Komikku"
    }
    "something that sounds like no app is not guessed" {
        AppMatch.best("Weltraumdelfin", apps) shouldBe null
        AppMatch.best("Lounge", apps) shouldBe null
    }
})
