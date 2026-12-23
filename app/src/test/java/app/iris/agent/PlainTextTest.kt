package app.iris.agent

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith

class PlainTextTest : StringSpec({
    "marks that slipped through are not shown" {
        PlainText.of("## Morgen\n**Mathe** fällt aus, siehe [Plan](https://schule.example.org/plan).") shouldBe "Morgen\nMathe fällt aus, siehe Plan."
        PlainText.of("- Milch\n* Eier\n  + Bio") shouldBe "• Milch\n• Eier\n  • Bio"
        PlainText.of("```text\nA\n```\n`B`") shouldBe "A\nB"
    }
    "what may be meant stays" {
        for (text in listOf("2 * 3 * 4 = 24", "Raum C#4 ist frei.", "Nr. #12", "-5 Grad", "snake_case_name", "a ** b", "Ist [das] so (wirklich)?")) PlainText.of(text) shouldBe text
    }
    "text that is still being written only grows, and ends as the finished text" {
        for (text in listOf(
            "Morgen um **15 Uhr** bist du beim Zahnarzt, __danach__ frei.", "## Morgen\n- Milch\n- **Eier**, 6 Stück\n* Brot\n\nMehr steht [im Plan](https://schule.example.org/plan).",
            "2 * 3 * 4 = 24", "a ** b", "snake_case_name und `Code`", "Raum C#4 ist frei, Nr. #12 nicht.",
        )) {
            val states = (1..text.length).map { PlainText.soFar(text.take(it)) }
            states.zipWithNext { before, after -> after shouldStartWith before }
            states.last() shouldBe PlainText.of(text)
        }
    }
    "half a mark is not shown" {
        PlainText.soFar("Morgen um **15") shouldBe "Morgen um 15"
        PlainText.soFar("Morgen um **15 Uhr*") shouldBe "Morgen um 15 Uhr"
        PlainText.soFar("Siehe [Plan](https://schule.exa") shouldBe "Siehe Plan"
        PlainText.soFar("Du brauchst:\n-") shouldBe "Du brauchst:"
    }
})
