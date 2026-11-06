package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf

class FallbackTest : StringSpec({
    fun p(label: String, prob: Float) = IntentClassifier.Prediction(label, prob, 0f)
    "sure enough runs" { Fallback.plan(listOf(p("timer_set", 0.8f), p("alarm_set", 0.1f)), "timer fuer zehn minuten") shouldBe Fallback.Plan.Run("timer_set") }
    "a near miss between two functions is asked back" {
        val plan = Fallback.plan(listOf(p("alarm_set", 0.42f), p("timer_set", 0.35f)), "stell mir was auf zehn")
        plan shouldBe Fallback.Plan.Clarify("alarm_set", "timer_set")
        Fallback.message(plan, true, false) shouldBe "Meinst du einen Wecker stellen oder einen Timer stellen?"
    }
    "a knowledge question says what is missing" {
        val plan = Fallback.plan(listOf(p("none", 0.5f), p("alarm_next", 0.2f)), "wann wurde die Mauer gebaut?")
        plan shouldBe Fallback.Plan.Knowledge
        Fallback.message(plan, true, false) shouldContain "Online-KI"
        Fallback.message(plan, true, true) shouldContain "frage dafür die Online-KI"
    }
    "short fragments ask what they refer to" {
        val plan = Fallback.plan(listOf(p("none", 0.3f)), "und danach")
        plan shouldBe Fallback.Plan.Fragment
        Fallback.message(plan, false, false, "weather") shouldContain "the weather"
    }
    "unsure but functional gets a suggestion" {
        Fallback.plan(listOf(p("weather", 0.45f), p("none", 0.4f)), "ich bin gespannt wie es draussen aussieht heute abend").shouldBeInstanceOf<Fallback.Plan.Suggest>()
    }
    "noise gets an example, never a random apology" {
        val plan = Fallback.plan(emptyList(), "asdf qwer zxcv uiop")
        plan shouldBe Fallback.Plan.Unknown
        Fallback.message(plan, false, false) shouldContain "for example"
    }
    "the previous function breaks a tie in its favour" {
        val top = listOf(p("calendar_create", 0.55f), p("calendar_query", 0.35f))
        Fallback.plan(top, "und am freitag", "calendar_query").shouldBeInstanceOf<Fallback.Plan.Clarify>()
        Fallback.plan(listOf(p("alarm_set", 0.80f), p("calendar_query", 0.15f)), "x y z", "calendar_query") shouldBe Fallback.Plan.Run("alarm_set")
    }
})
