package app.iris

import app.iris.skills.LyricsCommands
import app.iris.skills.TranslationCommands
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class OnlineLogicTest : StringSpec({
    "lyrics requests" {
        LyricsCommands.parse("Liedtext von Bohemian Rhapsody", "de") shouldBe "Bohemian Rhapsody"
        LyricsCommands.parse("lyrics for Yesterday", "en") shouldBe "Yesterday"
        LyricsCommands.parse("Wie wird das Wetter", "de") shouldBe null
    }
    "translation requests" {
        val r = TranslationCommands.parse("Übersetze guten Morgen ins Englische", "de")!!
        r.text shouldBe "guten Morgen"
        TranslationCommands.languageCode(r.target!!) shouldBe "en"
        val e = TranslationCommands.parse("how do you say thank you in Spanish", "en")!!
        e.text shouldBe "thank you"
        TranslationCommands.languageCode(e.target!!) shouldBe "es"
        TranslationCommands.parse("übersetze hallo", "de")!!.target shouldBe null
        TranslationCommands.parse("wie sagt man das in der Schule", "de") shouldBe null
    }
})
