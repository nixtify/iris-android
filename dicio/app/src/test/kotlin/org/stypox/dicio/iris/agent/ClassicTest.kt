package org.stypox.dicio.iris.agent

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.classic.ClassicIntents
import org.stypox.dicio.iris.classic.PersonaPhrases
import kotlin.random.Random

class ClassicTest : StringSpec({
    "alarm phrases with clock times" {
        ClassicIntents.parseAlarm("Stell mir einen Wecker auf 7 Uhr 30") shouldBe ClassicIntents.Time(7, 30)
        ClassicIntents.parseAlarm("Weck mich um 17 Uhr") shouldBe ClassicIntents.Time(17, 0)
        ClassicIntents.parseAlarm("Wecker auf 6:45") shouldBe ClassicIntents.Time(6, 45)
        ClassicIntents.parseAlarm("Wecker auf halb acht") shouldBe ClassicIntents.Time(7, 30)
    }
    "a timer for a clock time is an alarm, a timer for a duration is not" {
        ClassicIntents.parseAlarm("Kannst du mir bitte einen Timer für 17 Uhr stellen") shouldBe ClassicIntents.Time(17, 0)
        ClassicIntents.parseAlarm("Stell einen Timer für zehn Minuten") shouldBe null
        ClassicIntents.parseAlarm("Stell einen Timer für 10 Minuten") shouldBe null
    }
    "no invented times" {
        ClassicIntents.parseAlarm("Weck mich morgen früh") shouldBe null
        ClassicIntents.parseAlarm("Wecker um 25 Uhr") shouldBe null
        ClassicIntents.parseAlarm("Wie wird das Wetter") shouldBe null
    }
    "next alarm question" {
        ClassicIntents.wantsNextAlarm("Wann klingelt mein nächster Wecker?") shouldBe true
        ClassicIntents.wantsNextAlarm("Stell einen Wecker auf 7 Uhr") shouldBe false
    }
    "persona phrases: built-in styles only have confirmations" {
        PersonaPhrases.done(PersonaStyle.SASSY, Random(1)).isNotBlank() shouldBe true
    }
})
