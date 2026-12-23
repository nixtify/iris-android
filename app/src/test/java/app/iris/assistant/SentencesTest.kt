package app.iris.assistant

import app.iris.agent.PlainText
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import java.io.File

class SentencesTest : StringSpec({
    val abbreviations = Sentences.abbreviations { File("src/main/assets/$it").inputStream() }
    fun new() = Sentences(abbreviations)
    fun atOnce(text: String) = new().next(text, complete = true)
    fun byLetter(text: String) = new().let { s -> (1..text.length).flatMap { s.next(text.take(it)) } + s.next(text, complete = true) }
    fun split(text: String) = byLetter(text).also { it shouldBe atOnce(text) }.map { it.text }

    "a sentence is given out once the text goes on behind it" {
        val s = new()
        s.next("Morgen ist Mathe").shouldBeEmpty()
        s.next("Morgen ist Mathe.").shouldBeEmpty()
        s.next("Morgen ist Mathe. ").shouldBeEmpty()
        s.next("Morgen ist Mathe. D").map { it.text } shouldBe listOf("Morgen ist Mathe.")
        s.next("Morgen ist Mathe. Danach ist frei").shouldBeEmpty()
        s.next("Morgen ist Mathe. Danach ist frei", complete = true).map { it.text } shouldBe listOf("Danach ist frei")
        s.next("Morgen ist Mathe. Danach ist frei", complete = true).shouldBeEmpty()
    }
    "every kind of end" {
        split("Ja! Wirklich? Dann so: Erst Mathe. Und dann … Ferien.") shouldContainExactly listOf("Ja!", "Wirklich?", "Dann so:", "Erst Mathe.", "Und dann …", "Ferien.")
        split("Er sagte: „Komm.“ Dann ging er. (Wirklich.) Ende") shouldContainExactly listOf("Er sagte:", "„Komm.“", "Dann ging er.", "(Wirklich.)", "Ende")
        split("Warte... Jetzt!? Gut.") shouldContainExactly listOf("Warte...", "Jetzt!?", "Gut.")
        split("Well done! It is warm. Take a hat") shouldContainExactly listOf("Well done!", "It is warm.", "Take a hat")
    }
    "a line break ends a sentence at once, so every item of a list is one" {
        val s = new()
        s.next("Du brauchst:\n").map { it.text } shouldBe listOf("Du brauchst:")
        s.next("Du brauchst:\n- Milch\n- Eier").map { it.text } shouldBe listOf("• Milch")
        split("Du brauchst:\n\n- Milch\n- Eier, 6 Stück\n\nMehr nicht.") shouldContainExactly listOf("Du brauchst:", "• Milch", "• Eier, 6 Stück", "Mehr nicht.")
        split("1. Milch\n2. Eier") shouldContainExactly listOf("1. Milch", "2. Eier")
    }
    "an item of a numbered list is one by its number at the beginning of the line, however it goes on" {
        fun spoken(text: String) = byLetter(text).also { it shouldBe atOnce(text) }.joinToString(" ") { SpokenText.prepare(it.text, "de", it.listed) }
        spoken("1. **Milch:** frisch holen.\n2. **Eier:** sechs Stück.") shouldBe "erstens Milch: frisch holen. zweitens Eier: sechs Stück."
        spoken("1. Milch kaufen. Das reicht.\n2. Eier kaufen.") shouldBe "erstens Milch kaufen. Das reicht. zweitens Eier kaufen."
        spoken("Zu tun:\n\n1. Milch kaufen. Das reicht.\n2. Eier kaufen. Sechs Stück.\n\nMehr nicht.") shouldBe "Zu tun: erstens Milch kaufen. Das reicht. zweitens Eier kaufen. Sechs Stück. Mehr nicht."
        // and what only looks like one
        spoken("1. Hilfe leisten") shouldBe "erste Hilfe leisten"
        spoken("1. Stunde: Mathe. Raum B12.\n2. Stunde: Bio.") shouldBe "erste Stunde: Mathe. Raum Be zwölf. zweite Stunde: Bio."
        spoken("3. Stunde, in Raum B12. Danach frei.") shouldBe "dritte Stunde, in Raum Be zwölf. Danach frei."
    }
    "what looks like an end and is none" {
        for (text in listOf(
            "Am 22. Dezember ist frei.", "In der 3. Stunde hast du Bio.", "Nimm z. B. Milch mit.", "Dr. Muster ist um 14:05 da.", "Version 2.0 ist da.", "Das kostet 1.500 Euro.",
            "Siehe https://schule.example.org/plan.html?a=1 dort.", "Obst, Gemüse usw. Mehr nicht.", "Prof. Dipl.-Ing. Muster kommt am Mo. um acht.", "Das sind ca. 5 Min. Fußweg.",
            "It is 5 p.m. now.", "Mr. Example lives at No. 5, e.g. on Mon. and Tue.", "J. Muster schreibt.",
        )) split(text) shouldContainExactly listOf(text)
    }
    "an open mark holds the end back" {
        split("Das ist **sehr wichtig. Wirklich** so. Ja.") shouldContainExactly listOf("Das ist sehr wichtig. Wirklich so.", "Ja.")
        split("**Achtung!** Es regnet. Ja.") shouldContainExactly listOf("Achtung!", "Es regnet.", "Ja.")
        split("Siehe [Plan. Neu](https://schule.example.org/plan). Gut.") shouldContainExactly listOf("Siehe Plan. Neu.", "Gut.")
        split("Der Befehl `a. b` geht. Gut.") shouldContainExactly listOf("Der Befehl a. b geht.", "Gut.")
        split("a ** b. Das bleibt offen. Bis zur\nneuen Zeile. Dann geht es.") shouldContainExactly listOf("a ** b. Das bleibt offen. Bis zur", "neuen Zeile.", "Dann geht es.")
    }
    "a very long sentence is divided at its last comma" {
        val long = "Wenn morgen die Sonne scheint, " + "und wir alle zusammen mit den Rädern an den großen See hinter dem Wald fahren wollen, ".repeat(3) + "dann nimm bitte Wasser mit. Gut."
        val parts = split(long)
        parts.joinToString(" ") shouldBe long
        parts.size shouldBe 3
        parts.all { it.length <= Sentences.LONG } shouldBe true
    }
    "without a comma it waits for the next one" {
        val long = "Wort ".repeat(50) + "hier, und dann weiter. Ende."
        split(long) shouldContainExactly listOf("Wort ".repeat(50) + "hier,", "und dann weiter.", "Ende.")
    }
    "the text up to a sentence is what the chat shows of it" {
        val text = "## Morgen\n- **Mathe** fällt aus.\n- Bio nicht. Danach frei."
        atOnce(text).map { it.until } shouldContainExactly listOf("Morgen", "Morgen\n• Mathe fällt aus.", "Morgen\n• Mathe fällt aus.\n• Bio nicht.", PlainText.of(text))
    }
    "a replaced text only gives out what is new" {
        val s = new()
        s.next("Morgen ist Mathe. Danach Bio. Und").map { it.text } shouldBe listOf("Morgen ist Mathe.", "Danach Bio.")
        s.next("Morgen ist Mathe. Danach Kunst. Und Sport. Ja").map { it.text } shouldBe listOf("Danach Kunst.", "Und Sport.")
        // a third one may go back to the first
        s.next("Morgen ist Mathe. Danach Bio. Gut. Ja").map { it.text } shouldBe listOf("Gut.")
        // a sentence the text itself repeats is repeated
        split("Ja. Ja. Gut.") shouldContainExactly listOf("Ja.", "Ja.", "Gut.")
    }
    "only what the new text repeats from its beginning on is left out" {
        val s = new()
        s.next("Termine am Montag: Keine. Ich").map { it.text } shouldBe listOf("Termine am Montag:", "Keine.")
        s.startOver()
        s.next("Montag: Zahnarzt. Dienstag: Keine. Mittwoch: Sport.", complete = true).map { it.text } shouldBe listOf("Montag:", "Zahnarzt.", "Dienstag:", "Keine.", "Mittwoch:", "Sport.")
    }
    "what was dropped before it was said counts as new" {
        val s = new()
        s.next("Eins. Zwei. Drei. Ja").size shouldBe 3
        s.startOver(unsaid = 1)
        s.next("Eins. Zwei. Drei. Vier.", complete = true).map { it.text } shouldBe listOf("Drei.", "Vier.")
    }
    "the last text may be repeated alone or with the ones before it" {
        for ((text, new) in listOf("Zwei. Drei." to listOf("Drei."), "Eins. Zwei. Drei." to listOf("Drei."), "Eins. Drei. Zwei." to listOf("Drei.", "Zwei."))) {
            val s = new()
            s.next("Eins. Ja"); s.startOver(); s.next("Zwei. Ja"); s.startOver()
            s.next(text, complete = true).map { it.text } shouldBe new
        }
    }
    "read one by one the sentences sound like the whole text" {
        val examples = listOf(
            "Du hast Raum B12.", "im A1.8", "evang. Religion", "z. B. Mathe", "am 11.11.2026", "um 18:30 Uhr", "um 8:00 Uhr", "am 12. November", "21 Grad, 80%", "1 Minute", "1966 war das",
            "im Jahr 1945", "2026", "1500 Euro", "deine 1. Stunde", "in der 3. Stunde", "Welche App meinst du? 1. AniHyou, 2. Info",
            "Morgen um **15 Uhr** bist du beim Zahnarzt, __danach__ frei.", "## Morgen\n- Milch\n- **Eier**, 6 Stück\n* Brot\n\nMehr steht [im Plan](https://schule.example.org/plan).",
            "Am 22. Dezember um 14:05 kommt Dr. Muster. Die 3. Stunde (Raum B12) fällt aus! Sonst: 21 °C, 80 % Regen. Gut?", "Zu tun:\n1. Milch kaufen\n2. Eier kaufen\n3. Backen",
            "Das dauert ca. 5 Min. und kostet 2,50 Euro. Bis Fr. 18:00 Uhr, usw. Danach frei.",
        )
        fun words(s: String) = Regex("[\\p{L}\\d]+").findAll(s).map { it.value }.toList()
        for (text in examples) for (language in listOf("de", "en"))
            words(byLetter(text).joinToString(" ") { SpokenText.prepare(it.text, language, it.listed) }) shouldBe words(SpokenText.prepare(PlainText.of(text), language))
    }
})
