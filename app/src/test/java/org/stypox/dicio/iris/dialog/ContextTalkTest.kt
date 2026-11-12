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
})
