package app.iris.assistant

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SpokenTextTest : StringSpec({
    fun say(s: String) = SpokenText.prepare(s, "de")

    "rooms are spelled" {
        say("Du hast Raum B12.") shouldBe "Du hast Raum Be zwölf."
        say("im A1.8") shouldBe "im A eins Punkt acht"
    }
    "abbreviations are written out" {
        say("evang. Religion") shouldBe "evangelische Religion"
        say("z. B. Mathe") shouldBe "zum Beispiel Mathe"
    }
    "dates and times are put into words" {
        say("am 11.11.2026") shouldBe "am elften November zweitausendsechsundzwanzig"
        say("um 18:30 Uhr") shouldBe "um achtzehn Uhr dreißig"
        say("um 8:00 Uhr") shouldBe "um acht Uhr"
        say("am 12. November") shouldBe "am zwölften November"
        say("Am 12. November") shouldBe "Am zwölften November"
    }
    "plain numbers and units" {
        say("21 Grad, 80%") shouldBe "einundzwanzig Grad, achtzig Prozent"
        say("1 Minute") shouldBe "eine Minute"
    }
    "years are said in hundreds" {
        say("1966 war das") shouldBe "neunzehnhundertsechsundsechzig war das"
        say("im Jahr 1945") shouldBe "im Jahr neunzehnhundertfünfundvierzig"
        say("2026") shouldBe "zweitausendsechsundzwanzig"
        say("1500 Euro") shouldBe "eintausendfünfhundert Euro"
    }
    "ordinals are not counts" {
        say("deine 1. Stunde") shouldBe "deine erste Stunde"
        say("in der 3. Stunde") shouldBe "in der dritten Stunde"
        say("In der 3. Stunde") shouldBe "In der dritten Stunde"
        say("Welche App meinst du? 1. AniHyou, 2. Info") shouldBe "Welche App meinst du? erstens AniHyou, zweitens Info"
    }
})
