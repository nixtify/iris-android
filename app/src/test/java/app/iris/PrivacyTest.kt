package app.iris

import app.iris.assistant.Privacy
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class PrivacyTest : StringSpec({
    "school answers never reach the log or the cloud context" {
        Privacy.answer("untis", "Mathe um 8:00 in Raum R201", false) shouldBe Privacy.HIDDEN
        Privacy.answer("weather", "In Berlin sind es 12 Grad", false) shouldBe Privacy.HIDDEN
        Privacy.answer("tasks", "Milch kaufen", false) shouldBe Privacy.HIDDEN
    }
    "ordinary answers stay for learning" {
        Privacy.answer("joke", "Haha", false) shouldBe "Haha"
        Privacy.answer("time", "Es ist 8 Uhr", false) shouldBe "Es ist 8 Uhr"
    }
    "an answer inside a dialog is hidden, so names and titles are not kept" {
        Privacy.answer("", "Wie soll der Termin heißen?", true) shouldBe Privacy.HIDDEN
        Privacy.question("", "Arzttermin bei Dr. Beispiel", true, emptyList()) shouldBe Privacy.HIDDEN
    }
    "the wording of a school or weather question stays, only the place is masked" {
        Privacy.question("untis", "Zeig mir meine nächste Lesson", false, emptyList()) shouldBe "Zeig mir meine nächste Lesson"
        Privacy.question("weather", "Wie wird das Wetter in Berlin", false, listOf("berlin")) shouldBe "Wie wird das Wetter in ${Privacy.PLACE}"
    }
    "questions that contain names or facts are hidden completely" {
        Privacy.question("call", "Ruf Anna Beispiel an", false, emptyList()) shouldBe Privacy.HIDDEN
        Privacy.question("memory", "Merk dir mein Passwort ist abc", false, emptyList()) shouldBe Privacy.HIDDEN
    }
})
