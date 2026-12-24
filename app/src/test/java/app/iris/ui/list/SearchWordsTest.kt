package app.iris.ui.list

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SearchWordsTest : StringSpec({
    "words of one or two characters are short, each by itself" {
        mapOf(
            "" to (false to false), "  " to (false to false), "milch" to (false to true), "ei" to (true to false), "arzt am montag" to (true to true),
            // "ß" is looked for as "ss" too; characters nobody sees do not count; an emoji of two units is one
            "aß" to (false to true), "ß" to (true to false), "e\u200Bi" to (true to false), "😀😀" to (true to false), "Käs" to (false to true), "a\tb" to (true to false),
        ).forEach { (query, words) -> withClue(query) { SearchWords.of(query).let { it.short to it.long } shouldBe words } }
    }
})
