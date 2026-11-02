package org.stypox.dicio.iris.language

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.nlu.*
import org.stypox.dicio.iris.actions.*

class LanguageEnvelopeTest : StringSpec({
    listOf("Kannst du mir bitte sagen, Wetter morgen in Köln?","Ich möchte gerne Wetter morgen in Köln.","Hallo Iris, könntest du mir bitte Wetter morgen in Köln sagen?").take(2).forEach { s ->
        "polite German weather frame $s" { IntentRouter.route(CommandParaphrases.prepare(s),"de")!!.place shouldBe "Köln" }
    }
    mapOf("Kannst du mir bitte Spotify öffnen?" to "öffne Spotify","Could you please open Spotify?" to "open Spotify","Hallo Iris, bitte suche nach Rust." to "suche nach Rust").forEach { (a,b) ->
        "request envelope $a" { UtteranceEnvelope.clean(a) shouldBe b }
    }
    mapOf("Weter morgen in Köln" to "wetter morgen in Köln","Weckre morgen um 13 Uhr" to "wecker morgen um 13 Uhr","Kalned er" to "Kalned er").forEach { (a,b) ->
        "bounded correction $a" { CommandCorrections.correct(a) shouldBe b }
    }
    listOf("Rufe Becker an","öffne Weter","suche nach Kalendre","spiele Wether","Termin morgen namens Weter","Wetter in Weter").forEach { text ->
        "named payload remains intact: $text" { CommandCorrections.correct(text) shouldBe text }
    }
    "negated actions cannot authorize a positive command" {
        CommandParaphrases.isNegatedAction("Rufe Anna nicht an") shouldBe true
        CommandParaphrases.isNegatedAction("Erstelle einen Termin namens Nicht vergessen") shouldBe false
        CommandParaphrases.isNegatedAction("Habe ich morgen keine Termine?") shouldBe false
    }
    "all existing skill families tolerate a polite prefix without changing their payload" {
        val phrases=listOf("Wetter morgen in Köln","Timer für zehn Minuten","Rufe Anna an","öffne Spotify","berechne zwei plus drei","nächstes Lied","Taschenlampe einschalten","Wie viel Uhr ist es","Suche nach Kotlin","Erkenne Musik","Übersetze Hallo","Erzähl einen Witz","Navigiere nach Berlin","Lies meine Benachrichtigungen","Zeig den Liedtext")
        phrases.forEach { phrase -> UtteranceEnvelope.clean("Kannst du bitte $phrase?") shouldBe phrase }
    }
})
