package app.iris.ui.topics

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class TitleSearchTest : StringSpec({
    /** The title with what was found in brackets. */
    fun find(query: String, title: String) = TitleSearch(query).find(title)?.joinToString("") { if (it.hit) "[${it.text}]" else it.text }

    "a word is found in the middle, large or small" { find("KLAUSUR", "Matheklausur") shouldBe "Mathe[klausur]" }
    "accents and ß are no obstacle in either direction" {
        find("cafe", "Café am See") shouldBe "[Café] am See"
        find("müggel", "Ausflug zum Muggelsee") shouldBe "Ausflug zum [Muggel]see"
        find("strasse", "Neue Straße 4") shouldBe "Neue [Straße] 4"
        find("s", "Straße") shouldBe "[S]tra[ß]e"
    }
    "a letter in two pieces is marked as one" { find("cafe\u0301", "Cafe\u0301s") shouldBe "[Cafe\u0301]s" }
    "every word has to be there" {
        find("aus see", "Ausflug zum See") shouldBe "[Aus]flug zum [See]"
        find("aus berg", "Ausflug zum See") shouldBe null
    }
    "one letter is enough, no letter finds nothing" { find("x", "Max") shouldBe "Ma[x]"; find("  ", "Max") shouldBe null }
    "emoji stay whole" { find("ball", "⚽ Fußball") shouldBe "⚽ Fuß[ball]" }
})
