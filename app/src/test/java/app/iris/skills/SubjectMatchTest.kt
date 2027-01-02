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

    "a subject is found by any of the ones it joins" {
        for ((asked, subject) in listOf(
            "Wann habe ich Recht?" to "Wirtschaft und Recht", "Wann habe ich Wirtschaft?" to "Wirtschaft und Recht", "Hausaufgaben in Wirtschaft" to "Politik/Wirtschaft",
            "Habe ich morgen Werken?" to "Kunst & Werken", "Wann ist Ethik?" to "Ev. Religion/Ethik", "Wann habe ich Kunst?" to "Bildende Kunst", "Hausaufgaben in Zeichnen" to "Technisches Zeichnen",
        )) {
            SubjectMatch.find(asked, listOf("Deutsch", subject, "Mathematik")) shouldBe subject
            SubjectMatch.matches(subject, asked) shouldBe true
        }
        // two confessions in one lesson, and either names it
        SubjectMatch.matches("Ev./Kath. Religion", "katholische Religion") shouldBe true
        SubjectMatch.matches("Ev./Kath. Religion", "orthodoxe Religion") shouldBe false
    }

    "a word beside the subject is not the subject" {
        SubjectMatch.matches("Englisch Grundkurs", "Mathe Grundkurs") shouldBe false
        SubjectMatch.matches("Wirtschaft und Recht", "Mathe und Deutsch") shouldBe false
        SubjectMatch.find("wie wird das Wetter und der Verkehr", listOf("Wirtschaft und Recht", "Bildende Kunst")) shouldBe null
        // the subject of that name comes before one that only holds it
        val both = listOf("Natur und Technik", "Technik")
        for (subjects in listOf(both, both.reversed())) SubjectMatch.find("Hausaufgaben in Technik", subjects) shouldBe "Technik"
    }
})
