package app.iris.agent

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class PlainTextTest : StringSpec({
    "marks that slipped through are not shown" {
        PlainText.of("## Morgen\n**Mathe** fällt aus, siehe [Plan](https://schule.example.org/plan).") shouldBe "Morgen\nMathe fällt aus, siehe Plan."
        PlainText.of("- Milch\n* Eier\n  + Bio") shouldBe "• Milch\n• Eier\n  • Bio"
        PlainText.of("```text\nA\n```\n`B`") shouldBe "A\nB"
    }
    "what may be meant stays" {
        for (text in listOf("2 * 3 * 4 = 24", "Raum C#4 ist frei.", "Nr. #12", "-5 Grad", "snake_case_name", "a ** b", "Ist [das] so (wirklich)?")) PlainText.of(text) shouldBe text
    }
})
