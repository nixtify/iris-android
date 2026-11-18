package app.iris.assistant

import app.iris.assistant.AiRouting.Decision
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

/** The sentences are from a real conversation log (invented content only where it names nothing private). */
class AiRoutingTest : StringSpec({
    val longTasks = "Kannst du mir bitte einen Eintrag für morgen erstellen oder mich daran erinnern, dass ich morgen noch zur Schule muss und danach mit dem Hund rausgehen muss. Und danach muss ich auch noch Döner kaufen."
    val alarm = "Kannst du bitte einen Wecker für 16 und 1 erstellen? Er soll mich wecken halt, das freue ich mich schon auf."
    val reference = "Ja, aber wann wollte ich den denn haben?"

    "level 1 changes nothing, whatever the sentence" {
        listOf(longTasks, alarm, reference, "wer hat den Eiffelturm gebaut").forEach { AiRouting.decide(AiLevel.SPARING, it, false) shouldBe Decision.LOCAL }
    }
    "a short answer to an open question always stays local" {
        listOf(AiLevel.BALANCED, AiLevel.SMART, AiLevel.AI_FIRST).forEach {
            AiRouting.decide(it, longTasks, openQuestion = true) shouldBe Decision.LOCAL
            AiRouting.decide(it, "um halb sechs", openQuestion = true) shouldBe Decision.LOCAL
        }
    }
    "simple commands stay local at every level" {
        listOf("Stell einen Timer auf 5 Minuten", "Wie spät ist es", "Mach das Licht aus", "Lauter bitte", "Zeig mir meine Erinnerungen", "Stopp", "Set a timer for 10 minutes")
            .forEach { s -> AiLevel.entries.forEach { AiRouting.decide(it, s, false) shouldBe Decision.LOCAL } }
    }
    "level 2: a question about an earlier turn goes to the AI as a question" {
        AiRouting.decide(AiLevel.BALANCED, reference, false) shouldBe Decision.TALK
        AiRouting.decide(AiLevel.BALANCED, "Warum steht der Wecker jetzt auf 16.30 Uhr und nicht auf 17.30 Uhr?", false) shouldBe Decision.TALK
    }
    "level 2: a long sentence with several tasks is split into commands" {
        AiRouting.decide(AiLevel.BALANCED, longTasks, false) shouldBe Decision.SPLIT
    }
    "level 2 leaves a medium sentence with one task alone, level 3 does not" {
        AiRouting.decide(AiLevel.BALANCED, alarm, false) shouldBe Decision.LOCAL
        AiRouting.decide(AiLevel.SMART, alarm, false) shouldBe Decision.SPLIT
    }
    "level 3 still keeps short commands local" {
        AiRouting.decide(AiLevel.SMART, "Erinnere mich morgen an den Zahnarzt", false) shouldBe Decision.LOCAL
    }
    "level 4 hands everything but simple commands to the AI" {
        AiRouting.decide(AiLevel.AI_FIRST, "Erinnere mich morgen an den Zahnarzt", false) shouldBe Decision.SPLIT
        AiRouting.decide(AiLevel.AI_FIRST, "Wer hat den Eiffelturm gebaut", false) shouldBe Decision.TALK
        AiRouting.decide(AiLevel.AI_FIRST, reference, false) shouldBe Decision.TALK
    }
    "a missing or invalid stored step falls back to balanced" {
        AiLevel.of(0) shouldBe AiLevel.BALANCED
        AiLevel.of(4) shouldBe AiLevel.AI_FIRST
    }

    "the commands the AI wrote are cleaned and limited" {
        AiRouting.commands("1. Erinnere mich morgen um 8 Uhr an die Schule\n- „Erinnere mich morgen an den Hund“\n\n3) Kaufe Döner") shouldBe
            listOf("Erinnere mich morgen um 8 Uhr an die Schule", "Erinnere mich morgen an den Hund", "Kaufe Döner")
        AiRouting.commands("QUESTION") shouldBe null
        AiRouting.commands("") shouldBe emptyList<String>()
        AiRouting.commands((1..9).joinToString("\n") { "Befehl $it" })!!.size shouldBe 5
    }

    "a request in question form is a command for the AI to split, not a question to answer" {
        val polite = "Und kannst mir eine Erinnerung erstellen morgen um 16 Uhr und gleichzeitig eine Uhr stellen dafür?"
        AiRouting.decide(AiLevel.SMART, polite, false) shouldBe Decision.SPLIT
        AiRouting.decide(AiLevel.AI_FIRST, "Kannst du mir bitte einen Wecker stellen für morgen früh?", false) shouldBe Decision.SPLIT
        AiRouting.decide(AiLevel.AI_FIRST, "Wer hat den Eiffelturm gebaut?", false) shouldBe Decision.TALK
    }
})
