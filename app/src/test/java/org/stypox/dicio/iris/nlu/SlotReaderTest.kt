package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.LocalTime

/** End-to-end for the net-first chain: the label comes from the network, the details must come out of messy spoken sentences. */
class SlotReaderTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    fun r(label: String, s: String) = SlotReader.routed(label, s, today)!!

    "timers keep the duration through noise" {
        r("timer_set", "Timer for 10 minutes.").duration!!.seconds shouldBe 600
        r("timer_set", "Hey Iris, can you uh put a timer on for five minutes?").duration!!.seconds shouldBe 300
        r("timer_set", "stell mir bitte einen Timer auf zwanzig Minuten").duration!!.seconds shouldBe 1200
        r("timer_set", "Timer please").clarification shouldBe Clarification.DURATION
    }
    "timer names survive" {
        r("timer_set", "Timer für zehn Minuten namens Nudeln").timerName shouldBe "Nudeln"
    }
    "alarms keep the time and ask when it is missing" {
        r("alarm_set", "wake me up at six thirty").time shouldBe LocalTime.of(6, 30)
        r("alarm_set", "weck mich um sieben").time shouldBe LocalTime.of(7, 0)
        r("alarm_set", "set an alarm").clarification shouldBe Clarification.TIME
        r("alarm_next", "when does my alarm go off").kind shouldBe IntentKind.ALARM_NEXT
        r("alarm_list", "which alarms do I have").kind shouldBe IntentKind.ALARM_LIST
    }
    "calendar reads keep the day" {
        r("calendar_query", "Kalender for tomorrow.").date!!.date shouldBe today.plusDays(1)
        r("calendar_query", "is tomorrow booked").date!!.date shouldBe today.plusDays(1)
        r("calendar_query", "wie sieht es morgen aus").kind shouldBe IntentKind.CALENDAR_QUERY
    }
    "weather without a place asks, with a place keeps it" {
        r("weather", "will it rain tomorrow").clarification shouldBe Clarification.PLACE
        r("weather", "will it rain tomorrow").date!!.date shouldBe today.plusDays(1)
    }
    "time and date need no details" {
        r("time", "darf ich fragen wie viel Uhr wir haben").kind shouldBe IntentKind.TIME
        r("date", "welcher Tag ist heute").kind shouldBe IntentKind.DATE
    }
    "flashlight is a pure label" {
        SlotReader.flashlight("flashlight_on") shouldBe true
        SlotReader.flashlight("flashlight_off") shouldBe false
        SlotReader.flashlight("weather") shouldBe null
    }
    "labels without a typed path fall back" {
        SlotReader.routed("school_homework", "homework tomorrow", today) shouldBe null
    }
})

class PastDatesTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    "history words give past days" {
        DateExtractor.extract("was kam gestern raus", today).slot!!.date shouldBe today.minusDays(1)
        DateExtractor.extract("what aired yesterday", today).slot!!.date shouldBe today.minusDays(1)
        DateExtractor.extract("vorgestern", today).slot!!.date shouldBe today.minusDays(2)
        DateExtractor.extract("vor 3 tagen", today).slot!!.date shouldBe today.minusDays(3)
        DateExtractor.extract("last monday", today).slot!!.date shouldBe LocalDate.of(2026, 11, 2)
        DateExtractor.extract("letzte woche", today).slot!!.date shouldBe today.minusDays(7)
    }
    "the past is refused where it makes no sense" {
        SlotReader.routed("weather", "wetter gestern", today)!!.clarification shouldBe Clarification.INVALID_DATE
        SlotReader.routed("alarm_set", "weck mich gestern um sieben", today)!!.clarification shouldBe Clarification.INVALID_DATE
        SlotReader.routed("calendar_query", "was war gestern im kalender", today)!!.clarification shouldBe null
    }

    "a task's title is only what is to be done, not the words around it" {
        SlotReader.taskTitle("Can you create a task for me bringing the dog outside?") shouldBe "bringing the dog outside"
        SlotReader.taskTitle("create a task to call the plumber") shouldBe "call the plumber"
        SlotReader.taskTitle("erstelle mir eine Aufgabe für mich Brot kaufen") shouldBe "Brot kaufen"
        SlotReader.taskTitle("add a task called buy milk") shouldBe "buy milk"
    }
})
