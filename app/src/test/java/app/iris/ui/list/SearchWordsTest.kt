package app.iris.ui.list

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SearchWordsTest : StringSpec({
    "a search of nothing but words of one or two characters is told apart" {
        mapOf(
            "" to false, "  " to false, "milch" to false, "ei" to true, "arzt am montag" to false, "am 8" to true,
            // "ß" is looked for as "ss" too; characters nobody sees do not count; an emoji of two units is one
            "aß" to false, "ß" to true, "e\u200Bi" to true, "😀😀" to true, "Käs" to false, "a\tb" to true,
        ).forEach { (query, short) -> withClue(query) { SearchWords.areAllShort(query) shouldBe short } }
    }
})
