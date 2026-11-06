package org.stypox.dicio.iris.dialog

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.LocalTime
import org.stypox.dicio.iris.nlu.IntentKind

class EllipsisTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    "a day fragment keeps the function and the place" {
        val last = Frame("weather", routed = org.stypox.dicio.iris.nlu.RoutedIntent(IntentKind.WEATHER, org.stypox.dicio.iris.nlu.DateSlot(today), place = "Berlin"))
        val f = Ellipsis.apply(last, "und morgen?", today)!!
        f.routed!!.place shouldBe "Berlin"
        f.routed!!.date!!.date shouldBe today.plusDays(1)
    }
    "a correction replaces only what it names" {
        val last = Frame("alarm_set", routed = org.stypox.dicio.iris.nlu.RoutedIntent(IntentKind.ALARM_SET, time = LocalTime.of(7, 0)))
        Ellipsis.apply(last, "nein, um acht", today)!!.routed!!.time shouldBe LocalTime.of(8, 0)
    }
    "nothing to change means not a follow-up" {
        Ellipsis.apply(Frame("timer_set", routed = org.stypox.dicio.iris.nlu.RoutedIntent(IntentKind.TIMER_SET)), "und dann", today) shouldBe null
    }
    "a person can be corrected" {
        val last = Frame("call", slots = mapOf("person" to "Anna"))
        Ellipsis.apply(last, "nein, Tom", today)!!.slots["person"] shouldBe "Tom"
    }
    "pronouns and missing values come from the conversation" {
        val st = DialogState()
        st.remember(Entity("contact", "Anna"))
        FrameBuilder.fill(Frame("call", slots = mapOf("person" to "ihn")), st).slots["person"] shouldBe "Anna"
        FrameBuilder.fill(Frame("call"), st).slots["person"] shouldBe "Anna"
        FrameBuilder.fill(Frame("call", slots = mapOf("person" to "Tom")), st).slots["person"] shouldBe "Tom"
    }
    "the builder reads typed details" {
        FrameBuilder.build("call", "ruf meine Mutter an", today).slots["person"] shouldBe "Mutter"
        FrameBuilder.build("timer_set", "timer for 10 minutes", today).routed!!.duration!!.seconds shouldBe 600
        FrameBuilder.build("school_timetable", "und morgen", today).untis!!.from shouldBe today.plusDays(1)
    }
})
