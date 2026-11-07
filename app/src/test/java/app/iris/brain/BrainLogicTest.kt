package app.iris.brain

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.collections.shouldContain
import java.time.LocalDate
import org.stypox.dicio.iris.dialog.Ellipsis
import org.stypox.dicio.iris.dialog.Entity
import org.stypox.dicio.iris.dialog.FrameBuilder
import org.stypox.dicio.iris.dialog.ListTalk
import org.stypox.dicio.iris.dialog.SlotFill
import org.stypox.dicio.iris.dialog.SubjectMatch
import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.RoutedIntent

/** Everything around the network that is plain logic: context text, output decoding, and the typed readers the network's decisions are applied with. */
class BrainLogicTest : StringSpec({
    val today = LocalDate.of(2026, 11, 6)   // a Friday

    "an empty conversation is described as nothing yet" { BrainContext().compose() shouldBe "nothing yet" }

    "the context names the last function, the list on screen with its focus, and what Iris waits for" {
        val c = BrainContext(last = "school_next_lesson", shown = "lesson", titles = listOf("Mathe", "Englisch"), focus = 0, expect = "slot", slot = "time")
        c.compose() shouldBe "last: next lesson; screen: lesson list: Mathe, Englisch; focus 1; waiting: slot time"
    }

    "the output layout (labels and offsets per head) is read from meta.txt" {
        val meta = BrainMeta.parse(listOf("act:0:a,b,c", "nav:3:none,after", "total: 5"))
        meta.total shouldBe 5
        meta.labels.getValue("act") shouldBe listOf("a", "b", "c")
        meta.offsets.getValue("nav") shouldBe 3
    }

    "typed readers: the nth lesson, a subject on screen, a day after a subject" {
        val items = listOf(Entity("lesson", "Mathematik"), Entity("lesson", "Englisch"), Entity("lesson", "Sport"))
        ListTalk.ordinalIn("die dritte Stunde") shouldBe 3
        ListTalk.navOf("nth", "die dritte", items) shouldBe ListTalk.Nav.Ordinal(3)
        ListTalk.navOf("subject", "und Mathe?", items) shouldBe ListTalk.Nav.Subject("Mathematik")
        ListTalk.navOf("after", "danach", items) shouldBe ListTalk.Nav.After
        ListTalk.navOf("none", "danach", items) shouldBe null
        ListTalk.attrOf("room") shouldBe ListTalk.Attr.ROOM
        ListTalk.attrOf("none") shouldBe null
    }

    "a subject named in a sentence is matched against the subjects that exist" {
        val subjects = listOf("Mathematik", "Englisch", "Biologie", "Sport")
        SubjectMatch.find("Hausaufgaben in Mathe", subjects) shouldBe "Mathematik"
        SubjectMatch.find("homework for English", subjects) shouldBe "Englisch"
        SubjectMatch.find("wann habe ich Bio", subjects) shouldBe "Biologie"
        SubjectMatch.find("wie wird das Wetter", subjects) shouldBe null
        SubjectMatch.matches("Mathematik", "Hausaufgaben in Mathe") shouldBe true
        SubjectMatch.matches("Englisch", "Hausaufgaben in Mathe") shouldBe false
    }

    "an answer to a question for a value fills the gap it was asked for" {
        val timer = RoutedIntent(IntentKind.TIMER_SET, clarification = Clarification.DURATION)
        SlotFill.apply(timer, "zehn Minuten")?.duration?.toMinutes() shouldBe 10
        SlotFill.apply(timer, "irgendwas") shouldBe null
        val alarm = RoutedIntent(IntentKind.ALARM_SET, clarification = Clarification.TIME)
        SlotFill.apply(alarm, "um acht Uhr")?.time?.hour shouldBe 8
    }

    "the network's source heads decide which values count as said in the sentence" {
        val said = FrameBuilder.build("weather", "wie wird das Wetter morgen in Berlin", today, mapOf("src_date" to "utt", "src_place" to "utt"))
        said.explicit shouldContain "date"; said.explicit shouldContain "place"
        val carried = FrameBuilder.build("weather", "und dort?", today, mapOf("src_place" to "ctx"))
        carried.explicit.contains("place") shouldBe false
    }

    "homework for one subject carries the subject head into the request" {
        val f = FrameBuilder.build("school_homework", "Hausaufgaben in Mathe", today, mapOf("src_subject" to "utt"))
        f.explicit shouldContain "subject"
        f.heads["src_subject"] shouldBe "utt"
    }

    "'my next exam' asks for one exam, 'my exams' for the list" {
        FrameBuilder.build("school_exams", "wann ist meine nächste Klausur", today, mapOf("fut" to "next")).untis?.single shouldBe true
        FrameBuilder.build("school_exams", "welche Klausuren habe ich", today).untis?.single shouldBe false
    }

    "anime: 'does anything still air today' keeps the own-list scope and a revision moves the day" {
        val f = FrameBuilder.build("anime_airing", "kommt heute noch ein Anime raus", today, mapOf("fut" to "upcoming"))
        f.slots["fut"] shouldBe "upcoming"
        f.slots["scope"] shouldBe null
        val all = FrameBuilder.build("anime_airing", "alle Anime morgen", today, mapOf("scope" to "all"))
        all.slots["scope"] shouldBe "all"
        val moved = Ellipsis.apply(all, "und übermorgen?", today)
        moved?.slots?.get("from") shouldBe today.plusDays(2).toString()
        moved?.slots?.get("scope") shouldBe "all"
    }

    "a list stays on screen only while the conversation keeps talking about it" {
        val state = org.stypox.dicio.iris.dialog.DialogState()
        val lessons = org.stypox.dicio.iris.dialog.ShownList("lesson", listOf(Entity("lesson", "Mathematik"), Entity("lesson", "Englisch")), -1)
        state.show(lessons)
        state.done(FrameBuilder.build("school_timetable", "Stundenplan", today), "Mathematik, Englisch")
        state.shownFresh() shouldBe lessons
        // a turn that shows nothing (the flashlight) takes the list off the screen: "and on" must not be read as a question about the lessons
        state.done(FrameBuilder.build("flashlight_on", "Licht", today), "Taschenlampe an")
        state.shownFresh() shouldBe null
        state.brainContext().shown shouldBe ""
    }

    "'can you open?' names no app, so Iris asks which one" {
        FrameBuilder.build("open_app", "Can you open?", today).slots["app"] shouldBe null
        FrameBuilder.build("open_app", "open Spotify", today).slots["app"] shouldBe "Spotify"
    }

    "a day of the weather week is answered from memory" {
        val d = Entity("weatherday", "Donnerstag", mapOf("high" to "12°", "low" to "4°", "rain" to "70", "condition" to "Regen"))
        val say = ListTalk.say(d, ListTalk.Ask(null, null), true)
        (say.contains("Donnerstag") && say.contains("70")) shouldBe true
    }

    "the log hides places even when they were not recognised, and what is searched" {
        app.iris.assistant.Privacy.question("weather", "Weather for the next week in Lülstdorf.", false, emptyList()) shouldBe "Weather for the next week in <Ort>."
        app.iris.assistant.Privacy.question("weather", "wie wird das Wetter morgen", false, emptyList()) shouldBe "wie wird das Wetter morgen"
        app.iris.assistant.Privacy.question("search", "Search for Edinburgh", false, emptyList()) shouldBe app.iris.assistant.Privacy.HIDDEN
    }
})
