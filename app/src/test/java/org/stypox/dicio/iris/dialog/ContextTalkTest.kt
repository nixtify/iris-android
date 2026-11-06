package org.stypox.dicio.iris.dialog

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.time.LocalDate
import org.stypox.dicio.iris.nlu.DateSlot
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent

class ContextTalkTest : StringSpec({
    val today = LocalDate.of(2026, 11, 5)
    val weather = Entity("weather", "Berlin", mapOf("period" to "morgen", "condition" to "bewölkt", "temperature" to "7°", "range" to "4° bis 9°", "rain" to "70"))

    "weather follow-ups are answered from the weather just shown" {
        WeatherTalk.detect("brauche ich einen Schirm?", today) shouldBe WeatherTalk.Attr.RAIN
        WeatherTalk.detect("und wie warm ist es?", today) shouldBe WeatherTalk.Attr.TEMPERATURE
        WeatherTalk.detect("brauche ich eine Jacke", today) shouldBe WeatherTalk.Attr.CLOTHES
        WeatherTalk.say(weather, WeatherTalk.Attr.RAIN, true) shouldContain "Schirm"
        WeatherTalk.say(weather, WeatherTalk.Attr.CLOTHES, true) shouldContain "Jacke"
    }
    "a new day or place is a new weather request, not a follow-up" {
        WeatherTalk.detect("brauche ich morgen einen Schirm", today) shouldBe null
        WeatherTalk.detect("regnet es in München", today) shouldBe null
        WeatherTalk.detect("stell einen Timer", today) shouldBe null
    }
    "homework, exams and anime lists answer from memory" {
        val hw = Entity("homework", "Mathematik", mapOf("text" to "S. 334 lesen", "due" to "Montag"))
        ListTalk.say(hw, ListTalk.Ask(null, ListTalk.Attr.DUE), true) shouldBe "Mathematik: fällig Montag."
        ListTalk.say(hw, ListTalk.Ask(null, ListTalk.Attr.WHAT), true) shouldContain "S. 334"
        val ex = Entity("exam", "Physik", mapOf("day" to "Freitag", "start" to "07:50", "end" to "12:15", "rooms" to "C35"))
        ListTalk.say(ex, ListTalk.Ask(null, ListTalk.Attr.ROOM), true) shouldBe "Physik: Raum C35."
        val an = Entity("anime", "Frieren", mapOf("episode" to "6", "time" to "Freitag 18:00", "progress" to "5"))
        ListTalk.say(an, ListTalk.Ask(null, ListTalk.Attr.TIME), true) shouldBe "Frieren Folge 6: Freitag 18:00."
        ListTalk.detect("bis wann ist das fällig?", listOf(hw))?.attr shouldBe ListTalk.Attr.DUE
    }
    "date and place words point back to the turn before" {
        val st = DialogState()
        st.done(Frame("weather", routed = RoutedIntent(IntentKind.WEATHER, DateSlot(today.plusDays(1)), place = "Berlin")), "x")
        val cal = Frame("calendar_query", routed = RoutedIntent(IntentKind.CALENDAR_QUERY, DateSlot(today)))
        Carry.apply(cal, "und was steht dann im Kalender", st, today).routed!!.date!!.date shouldBe today.plusDays(1)
        Carry.apply(cal, "what is in my calendar on that day", st, today).routed!!.date!!.date shouldBe today.plusDays(1)
        Carry.apply(cal, "was steht heute im Kalender", st, today).routed!!.date!!.date shouldBe today
        val w = Frame("weather", routed = RoutedIntent(IntentKind.WEATHER, DateSlot(today)))
        Carry.apply(w, "und wie ist das Wetter dort", st, today).routed!!.place shouldBe "Berlin"
    }
})

class SwitchAndPickTest : StringSpec({
    "an object-less switch command means the switch used last" {
        Toggle.resolve("und wieder aus", "flashlight_on") shouldBe "flashlight_off"
        Toggle.resolve("mach es wieder an", "flashlight_off") shouldBe "flashlight_on"
        Toggle.resolve("turn it off again", "flashlight_on") shouldBe "flashlight_off"
        Toggle.resolve("switch it back", "flashlight_on") shouldBe "flashlight_off"
        Toggle.resolve("umschalten", "music_play") shouldBe "music_pause"
        Toggle.resolve("und wieder an", "music_pause") shouldBe "music_play"
    }
    "a command with an object, or no switch before, is not a toggle" {
        Toggle.resolve("schalte das Wlan aus", "flashlight_on") shouldBe null
        Toggle.resolve("und wieder aus", "weather") shouldBe null
        Toggle.resolve("ich brauche Licht", "flashlight_off") shouldBe null
    }
    "options are chosen any way people say it" {
        val items = listOf(Entity("contact", "Anna", mapOf("label" to "Mobil", "number" to "1")), Entity("contact", "Anna", mapOf("label" to "Arbeit", "number" to "2")), Entity("contact", "Anna", mapOf("label" to "Privat", "number" to "3")))
        PickTalk.pick("die erste", items) shouldBe 0
        PickTalk.pick("the second one", items) shouldBe 1
        PickTalk.pick("die letzte bitte", items) shouldBe 2
        PickTalk.pick("die Arbeitsnummer", items) shouldBe 1
        PickTalk.pick("Arbeit", items) shouldBe 1
        PickTalk.pick("nimm die Mobil", items) shouldBe 0
        PickTalk.pick("wie wird das Wetter", items) shouldBe null
    }
})
