package org.stypox.dicio.iris.nlu

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class NetCommandsTest : StringSpec({
    "speech noise is removed but German um stays" {
        NetCommands.clean("Hey Iris, can you uh put a timer on for five minutes?") shouldBe "put a timer on for five minutes"
        NetCommands.clean("weck mich um sieben") shouldBe "weck mich um sieben"
    }
    "details for open app, search, call, navigation" {
        SlotReader.appName("Can you search up uh YouTube music?") shouldBe "YouTube music"
        SlotReader.appName("Open WhatsApp.") shouldBe "WhatsApp"
        SlotReader.searchQuery("Not open app search for uh web extension.") shouldBe "web extension"
        SlotReader.callTarget("ruf meine Mutter an") shouldBe "Mutter"
        SlotReader.callTarget("patch me through to Tom") shouldBe "Tom"
        SlotReader.callTarget("call") shouldBe null
        SlotReader.destination("navigier mich zum Hauptbahnhof") shouldBe "Hauptbahnhof"
        SlotReader.destination("how do I get to the nearest gas station") shouldBe "the nearest gas station"
    }
    "facts, tasks and music queries" {
        SlotReader.fact("merk dir dass mein Schlüssel im Flur liegt") shouldBe "mein Schlüssel im Flur liegt"
        SlotReader.taskTitle("Create a task. Döner kaufen.") shouldBe "Döner kaufen"
        SlotReader.musicQuery("play some jazz") shouldBe "some jazz"
        SlotReader.musicQuery("pick up the music where I stopped") shouldBe null
        SlotReader.musicQuery("spiel weiter") shouldBe null
    }
    "school labels keep the day" {
        val today = java.time.LocalDate.of(2026, 11, 5)
        val r = org.stypox.dicio.iris.untis.UntisCommands.forView(SlotReader.untisView("school_timetable")!!, "We have to go to school tomorrow", today)
        r.from shouldBe today.plusDays(1)
        org.stypox.dicio.iris.untis.UntisCommands.forView(SlotReader.untisView("school_homework")!!, "Uh have I homework to do?", today).from shouldBe today
    }
})
