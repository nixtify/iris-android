package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class FollowUpsTest : StringSpec({
    "after that" {
        for (s in listOf("danach die stunde?", "und danach?", "und dann?", "and after that?", "what comes next", "und die nächste", "dann")) FollowUps.detect(s) shouldBe FollowUps.Kind.After
    }
    "after a subject" {
        FollowUps.detect("und nach Biologie?") shouldBe FollowUps.Kind.AfterSubject("Biologie")
        FollowUps.detect("and after maths?") shouldBe FollowUps.Kind.AfterSubject("maths")
    }
    "where, repeat" {
        FollowUps.detect("und welcher Raum?") shouldBe FollowUps.Kind.Where
        FollowUps.detect("which room?") shouldBe FollowUps.Kind.Where
        FollowUps.detect("nochmal bitte") shouldBe null
        FollowUps.detect("noch einmal") shouldBe FollowUps.Kind.Repeat
        FollowUps.detect("say that again") shouldBe FollowUps.Kind.Repeat
    }
    "ordinary sentences are not follow-ups" {
        FollowUps.detect("wie wird das Wetter morgen") shouldBe null
        FollowUps.detect("ruf nach Hause an") shouldBe null
        FollowUps.detect("set a timer for ten minutes") shouldBe null
    }
})
