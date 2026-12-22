package org.stypox.dicio.iris.lumo

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LumoClaimsTest : StringSpec({
    "facts cannot be replaced by a free model answer" {
        listOf("Wetter morgen in Paris", "Habe ich morgen Zeit?", "Wann ist mein nächster Wecker?", "Wie viel Akku habe ich?", "What time is it?").forEach { LumoClaims.requiresTool(it) shouldBe true }
        LumoClaims.requiresTool("Wie funktioniert ein Wecker?") shouldBe false
    }
    "an answer that claims to have done something is recognised" {
        listOf("Ich habe den Wecker gestellt", "Alarm set for tomorrow", "Done!", "Erledigt.").forEach { LumoClaims.unsupportedCompletion(it) shouldBe true }
        LumoClaims.unsupportedCompletion("Welche Uhrzeit möchtest du?") shouldBe false
    }

    "the storm question is general current research, not weather and not a phone function" {
        LumoClaims.needsCurrentInfo("Welche aktuellen Meldungen gibt es über den Sturm in Amerika?") shouldBe true
        LumoClaims.requiresTool("Welche aktuellen Meldungen gibt es über den Sturm in Amerika?") shouldBe false
        LumoClaims.needsCurrentInfo("What are the latest news about the storm in America?") shouldBe true
        LumoClaims.needsCurrentInfo("Welche Nachrichten gibt es heute?") shouldBe true
        LumoClaims.needsCurrentInfo("Was gibt es Neues in Berlin?") shouldBe true
    }
    "weather, phone data and plain explanations are not current research" {
        LumoClaims.needsCurrentInfo("Wetter morgen in Paris") shouldBe false
        LumoClaims.needsCurrentInfo("Wie ist das aktuelle Wetter in Köln?") shouldBe false
        LumoClaims.needsCurrentInfo("Welche Benachrichtigungen habe ich?") shouldBe false
        LumoClaims.needsCurrentInfo("Welche Meldungen habe ich auf meinem Handy?") shouldBe false
        LumoClaims.needsCurrentInfo("Erkläre mir wie ein Sturm entsteht") shouldBe false
        LumoClaims.needsCurrentInfo("Wie spät ist es aktuell?") shouldBe false
        LumoClaims.needsCurrentInfo("Wie geht es dir?") shouldBe false
    }
})
