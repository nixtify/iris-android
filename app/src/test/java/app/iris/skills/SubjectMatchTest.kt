package app.iris.skills

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.dialog.SubjectMatch

/** Which subject is meant when two of them share a word. */
class SubjectMatchTest : StringSpec({
    "a confession is not taken for another one" {
        for (asked in listOf("Kath. Religion", "Wann habe ich katholische Religion?", "Religion rk")) {
            for (subject in listOf("Ev. Religion", "Ev Religion", "Religion ev.", "Religionslehre evangelisch")) {
                SubjectMatch.find(asked, listOf(subject)) shouldBe null
                SubjectMatch.matches(subject, asked) shouldBe false
            }
        }
        SubjectMatch.find("Ev. Religion", listOf("Kath. Religion")) shouldBe null
    }

    "of several the one that is named is found, wherever it stands" {
        val both = listOf("Ev. Religion", "Kath. Religion")
        for (subjects in listOf(both, both.reversed())) {
            SubjectMatch.find("Kath. Religion", subjects) shouldBe "Kath. Religion"
            SubjectMatch.find("wann habe ich evangelische Religion", subjects) shouldBe "Ev. Religion"
        }
        SubjectMatch.find("Hausaufgaben im Englisch LK", listOf("Englisch", "Englisch LK")) shouldBe "Englisch LK"
    }

    "without a confession both are meant" {
        for (subject in listOf("Ev. Religion", "Kath. Religion", "Religion", "Religion (ev)")) {
            SubjectMatch.matches(subject, "Religion") shouldBe true
            SubjectMatch.matches(subject, "Habe ich morgen Reli?") shouldBe true
        }
        SubjectMatch.matches("Religion", "Kath. Religion") shouldBe true
    }

    "a shortened word is the same confession, and other subjects have none" {
        SubjectMatch.matches("Kath. Religion", "katholisch") shouldBe true
        SubjectMatch.matches("Kath. Religionslehre", "RK Religion") shouldBe true
        SubjectMatch.matches("Religion evangelisch", "Ev. Religion") shouldBe true
        // "ev." is also short for "eventuell"
        SubjectMatch.find("Habe ich morgen ev. Sport?", listOf("Ev. Religion", "Sport")) shouldBe "Sport"
        SubjectMatch.matches("Sport", "Kath. Religion") shouldBe false
    }
})
