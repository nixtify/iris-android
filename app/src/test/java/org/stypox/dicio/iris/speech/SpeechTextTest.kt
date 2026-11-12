package org.stypox.dicio.iris.speech

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SpeechTextTest : StringSpec({
    "thinking dashes and compound hyphens become pauses and spaces" {
        SpeechText.clean("Der Anime-Gespräch läuft – leider nur kurz — oder doch") shouldBe "Der Anime Gespräch läuft, leider nur kurz, oder doch"
        SpeechText.clean("Wir sehen uns - bald") shouldBe "Wir sehen uns, bald"
        SpeechText.clean("Von 5-7 Uhr") shouldBe "Von 5 bis 7 Uhr"
        SpeechText.clean("From 5–7 pm", english = true) shouldBe "From 5 to 7 pm"
    }
    "markdown symbols are not read aloud" {
        SpeechText.clean("**Wichtig:** Das ist `Code` und *kursiv*.\n- Punkt eins\n- Punkt zwei") shouldBe "Wichtig: Das ist Code und kursiv. Punkt eins. Punkt zwei"
        SpeechText.clean("## Titel\nText") shouldBe "Titel Text"
        SpeechText.clean("[Hier](https://example.org) klicken") shouldBe "Hier klicken"
    }
    "abbreviations and units are spelled out, plain text is untouched" {
        SpeechText.clean("Das kostet ca. 5 Euro, z. B. morgen") shouldBe "Das kostet circa 5 Euro, zum Beispiel morgen"
        SpeechText.clean("Es sind 8 °C und 20 % Regen bei 15 km/h") shouldBe "Es sind 8 Grad Celsius und 20 Prozent Regen bei 15 Kilometer pro Stunde"
        SpeechText.clean("It is 8 °C, e.g. cold", english = true) shouldBe "It is 8 degrees Celsius, for example cold"
        SpeechText.clean("Es ist 14:30 Uhr und alles gut.") shouldBe "Es ist 14:30 Uhr und alles gut."
        SpeechText.clean("Hallo?") shouldBe "Hallo?"
    }
    "text that would become empty is kept" {
        SpeechText.clean("---") shouldBe "---"
    }
})
