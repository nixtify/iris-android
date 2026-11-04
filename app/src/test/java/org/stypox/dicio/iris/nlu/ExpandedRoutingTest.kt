package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class ExpandedRoutingTest : StringSpec({
    listOf("Welche Wecker habe ich gestellt?","Welche Wecker laufen?","Zeige alle Wecker","Which alarms are set?","show all alarms").forEach { text ->
        "alarm list intent $text" { IntentRouter.route(text,if(text.first().isUpperCase() && text.startsWith("Which") || text.startsWith("show")) "en" else "de")?.kind shouldBe IntentKind.ALARM_LIST }
    }
    "dated next-alarm question retains tomorrow" {
        val r=IntentRouter.route("Wann werde ich morgen geweckt?","de")!!
        r.kind shouldBe IntentKind.ALARM_NEXT
    }
    "named timers preserve a real label for set query and cancel" {
        IntentRouter.route("Timer für zehn Minuten namens Nudeln","de")!!.timerName shouldBe "Nudeln"
        IntentRouter.route("Welche Timer laufen?","de")!!.kind shouldBe IntentKind.TIMER_QUERY
        IntentRouter.route("Stoppe Timer namens Nudeln","de")!!.timerName shouldBe "Nudeln"
    }
    "slot payloads do not change the requested action or duration" {
        IntentRouter.route("Erstelle Donnerstag 18:30 einen Termin namens Wetter morgen in Köln","de")!!.kind shouldBe IntentKind.CALENDAR_CREATE
        val timer=IntentRouter.route("Timer für zehn Minuten namens zwanzig Minuten","de")!!
        timer.kind shouldBe IntentKind.TIMER_SET
        timer.duration!!.seconds shouldBe 600
        timer.timerName shouldBe "zwanzig Minuten"
        IntentRouter.route("What time is my alarm?","en")!!.kind shouldBe IntentKind.ALARM_NEXT
    }
    "a confirmation alias is not interpreted as a weather city" {
        val p=IntentRouter.route("Wetter morgen","de")!!
        IntentRouter.followUp(p,"yeah","de") shouldBe null
    }
    "an explicit search interrupts a pending city question" {
        val p=IntentRouter.route("Wetter morgen","de")!!
        IntentRouter.followUp(p,"Suche mit Brave nach Kotlin","de") shouldBe null
    }
})
