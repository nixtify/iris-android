package org.stypox.dicio.iris.dialog

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.time.LocalDate
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent

class ContextTalkTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    val weather = Entity("weather", "Berlin", mapOf("period" to "morgen", "condition" to "bewölkt", "temperature" to "7°", "range" to "4° bis 9°", "rain" to "70"))

    "homework, exams and anime lists answer from memory" {
        val hw = Entity("homework", "Mathematik", mapOf("text" to "S. 334 lesen", "due" to "Montag"))
        ListTalk.say(hw, ListTalk.Ask(null, ListTalk.Attr.DUE), true) shouldBe "Mathematik: fällig Montag."
        ListTalk.say(hw, ListTalk.Ask(null, ListTalk.Attr.WHAT), true) shouldContain "S. 334"
        val ex = Entity("exam", "Physik", mapOf("day" to "Freitag", "start" to "07:50", "end" to "12:15", "rooms" to "B12"))
        ListTalk.say(ex, ListTalk.Ask(null, ListTalk.Attr.ROOM), true) shouldBe "Physik: Raum B12."
        val an = Entity("anime", "Frieren", mapOf("episode" to "6", "time" to "Freitag 18:00", "progress" to "5"))
        ListTalk.say(an, ListTalk.Ask(null, ListTalk.Attr.TIME), true) shouldBe "Frieren Folge 6: Freitag 18:00."
        ListTalk.detect("bis wann ist das fällig?", listOf(hw))?.attr shouldBe ListTalk.Attr.DUE
    }
})

class SwitchAndPickTest : StringSpec({
    "options are chosen any way people say it" {
        val items = listOf(Entity("contact", "Anna", mapOf("label" to "Mobil", "number" to "1")), Entity("contact", "Anna", mapOf("label" to "Arbeit", "number" to "2")), Entity("contact", "Anna", mapOf("label" to "Privat", "number" to "3")))
        PickTalk.pick("die erste", items) shouldBe 0
        PickTalk.pick("the second one", items) shouldBe 1
        PickTalk.pick("die letzte bitte", items) shouldBe 2
        PickTalk.pick("die Arbeitsnummer", items) shouldBe 1
        PickTalk.pick("Arbeit", items) shouldBe 1
        PickTalk.pick("nimm die Mobil", items) shouldBe 0
        PickTalk.pick("wie wird das Wetter", items) shouldBe null
    }

    fun contact(name: String, label: String?) = Entity("contact", name, mapOf("label" to label.orEmpty()))
    val omas = listOf(contact("Oma Erika", "Mobil"), contact("Oma Erika", "Privat"), contact("Oma Else", "Mobil"))

    "name and label count together" {
        for (said in listOf("Else mobil", "die mobile von Else", "Else", "Oma Else bitte", "die dritte", "the last one")) {
            PickTalk.read(said, omas).run { left shouldBe listOf(2); sure shouldBe true }
        }
        PickTalk.pick("Erika privat", omas) shouldBe 1
        PickTalk.pick("Else privat", omas) shouldBe null
    }

    "several that fit are left, none of them is chosen" {
        PickTalk.read("mobil", omas).left shouldBe listOf(0, 2)
        PickTalk.read("Oma Erika", omas).left shouldBe listOf(0, 1)
        PickTalk.pick("mobil", omas) shouldBe null
    }

    "only whole words are a name" {
        val two = listOf(contact("Hanna Muster", "Mobil"), contact("Anna Beispiel", "Mobil"))
        PickTalk.pick("Anna", two) shouldBe 1
        PickTalk.pick("Hanna", two) shouldBe 0
        PickTalk.read("Else Beispiel", two).run { left shouldBe listOf(1); sure shouldBe false }
    }

    "a number that is a place and a name of another leaves both" {
        val taxis = listOf(contact("Taxi 2", "Mobil"), contact("Taxi 1", "Mobil"), contact("Taxi 3", "Mobil"))
        for (said in listOf("die 1", "eins", "Nummer 1", "1")) PickTalk.read(said, taxis).run { left shouldBe listOf(0, 1); sure shouldBe false }
        for ((said, index) in listOf("Taxi 1" to 1, "Taxi 2" to 0, "3" to 2, "die dritte" to 2, "die letzte" to 2)) PickTalk.read(said, taxis).run { left shouldBe listOf(index); sure shouldBe true }
    }

    "a longer word is not the label" {
        val two = listOf(contact("Anna", "Arbeit"), contact("Anna", "Mobil"))
        PickTalk.pick("die Arbeitsnummer", two) shouldBe 0
        PickTalk.read("Arbeitsamt", two).sure shouldBe false
    }

    "what it is not is no choice" {
        for (said in listOf("nicht Else", "keine", "nicht die erste", "not the first one")) PickTalk.read(said, omas).left shouldBe emptyList()
    }

    "a title that was said in full wins, and a part of a word is enough for an app" {
        val apps = listOf(Entity("app", "Muster Musik"), Entity("app", "Muster"), Entity("app", "BeispielMobil"))
        PickTalk.pick("Muster", apps) shouldBe 1
        PickTalk.pick("Muster Musik", apps) shouldBe 0
        PickTalk.pick("Beispiel", apps) shouldBe 2
        PickTalk.pick("die zweite", apps) shouldBe 1
    }

    "a request names a contact only with whole words" {
        for ((said, name) in listOf("Oma" to "Oma Erika", "meine Oma" to "Oma Erika", "Hans Peter" to "Hans-Peter Muster", "Dr. Bauer" to "Dr. Bauer")) PickTalk.says(said, contact(name, "Mobil")) shouldBe true
        for ((said, name) in listOf("Anna" to "Hanna Muster", "Martina" to "Martin Beispiel", "Dr. Brauer" to "Dr. Bauer", "Frau Klar" to "Frau Muster", "Taxi 1" to "Taxi 2", "meine" to "Oma")) PickTalk.says(said, contact(name, "Mobil")) shouldBe false
        for ((said, item) in listOf("Arbeitsamt" to contact("Arbeitsagentur", "Arbeit"), "Mobilfunkladen" to contact("Mobilfunk Muster", "Mobil"), "Mobil" to contact("Mobilfunk Muster", "Mobil"))) PickTalk.says(said, item) shouldBe false
    }

    "a yes with another name is no yes" {
        val hanna = contact("Hanna Muster", "Mobil")
        for (said in listOf("ja", "ja bitte", "Ja, Hanna", "genau", "mach das", "yes please")) PickTalk.agrees(said, hanna) shouldBe true
        for (said in listOf("ja, Anna", "das", "Anna", "Hanna", "nein", "ja, aber nicht jetzt")) PickTalk.agrees(said, hanna) shouldBe false
    }
})
