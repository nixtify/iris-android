package app.iris

import app.iris.assistant.Privacy
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class PrivacyTest : StringSpec({
    "school answers never reach the log or the cloud context" {
        Privacy.answer(setOf("untis"), "Mathe um 8:00 in Raum R201") shouldBe Privacy.HIDDEN
        Privacy.answer(setOf("weather"), "In Berlin sind es 12 Grad") shouldBe Privacy.HIDDEN
        Privacy.answer(setOf("tasks"), "Milch kaufen") shouldBe Privacy.HIDDEN
    }
    "where the question is hidden, the answer that names the same thing is hidden too" {
        for (skill in listOf("search", "lyrics", "translation", "favorite")) {
            Privacy.question(setOf(skill), "Google Scheidungsanwalt", emptyList()) shouldBe Privacy.HIDDEN
            Privacy.answer(setOf(skill), "Die Suche nach Scheidungsanwalt wurde geöffnet.") shouldBe Privacy.HIDDEN
        }
        Privacy.ofCore("device", "web_search") shouldBe "search"
        Privacy.ofAction("search.web") shouldBe "search"
    }
    "what the user listens to is hidden, whoever answered" {
        for (skill in listOf(Privacy.ofCore("device", "playing"), Privacy.ofAction("music.playing"))) Privacy.answer(setOf(skill), "Gerade läuft Beispiellied.") shouldBe Privacy.HIDDEN
        Privacy.answer(setOf(Privacy.ofCore("device", "volume")), "Lautstärke 40 Prozent.") shouldBe "Lautstärke 40 Prozent."
    }
    "ordinary answers stay for learning" {
        Privacy.answer(setOf("joke"), "Haha") shouldBe "Haha"
        Privacy.answer(setOf("time"), "Es ist 8 Uhr") shouldBe "Es ist 8 Uhr"
    }
    "an answer inside a dialog is hidden, so names and titles are not kept" {
        Privacy.answer(setOf(Privacy.DIALOG), "Wie soll der Termin heißen?") shouldBe Privacy.HIDDEN
        Privacy.question(setOf(Privacy.DIALOG), "Arzttermin bei Dr. Beispiel", emptyList()) shouldBe Privacy.HIDDEN
    }
    "the wording of a school or weather question stays, only the place is masked" {
        Privacy.question(setOf("untis"), "Zeig mir meine nächste Lesson", emptyList()) shouldBe "Zeig mir meine nächste Lesson"
        Privacy.question(setOf("weather"), "Wie wird das Wetter in Berlin", listOf("berlin")) shouldBe "Wie wird das Wetter in ${Privacy.PLACE}"
    }
    "questions that contain names or facts are hidden completely" {
        Privacy.question(setOf("call"), "Ruf Anna Beispiel an", emptyList()) shouldBe Privacy.HIDDEN
        Privacy.question(setOf("memory"), "Merk dir mein Passwort ist abc", emptyList()) shouldBe Privacy.HIDDEN
    }
})
