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

class DeviceLogTest : StringSpec({
    "sentences from the real device log" {
        app.iris.skills.AppOpenCommands.parse("Open WhatsApp.") shouldBe "WhatsApp"
        app.iris.skills.AppOpenCommands.parse("Open Untis mobile") shouldBe "Untis mobile"
        app.iris.skills.AppOpenCommands.parse("Öffne die Kamera") shouldBe "Kamera"
        app.iris.skills.AppOpenCommands.parse("mach Untis auf") shouldBe "Untis"
        app.iris.skills.AppOpenCommands.parse("open timer") shouldBe null
        app.iris.skills.SpokenLanguage.detect("Wie viel kosten aktuell Döner?", "en") shouldBe "de"
        app.iris.skills.SpokenLanguage.detect("Open WhatsApp", "de") shouldBe "en"
        app.iris.skills.SpokenLanguage.detect("Okay", "de") shouldBe "de"
        app.iris.skills.FuzzyTitle.rank("untis mobile", listOf("Untis Mobile", "Kamera", "WhatsApp"), 1, 0.62) shouldBe listOf("Untis Mobile")
        app.iris.skills.FuzzyTitle.rank("whatsapp", listOf("Untis Mobile", "Kamera", "WhatsApp"), 1, 0.62) shouldBe listOf("WhatsApp")
        app.iris.skills.SongCommands.matches("And you recognize the song?", "en") shouldBe true
        app.iris.skills.SongCommands.matches("Please start song recognition.", "en") shouldBe true
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse("Please search for Berlin", "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.SEARCH
        org.stypox.dicio.iris.actions.ExtraCommandParser.parse("Look for donor in Berlin", "en")?.kind shouldBe org.stypox.dicio.iris.actions.ExtraKind.SEARCH
        org.stypox.dicio.iris.chat.LocalChat.classify("Okay, cool.") shouldBe org.stypox.dicio.iris.chat.ChatKind.ACK
    }
})
