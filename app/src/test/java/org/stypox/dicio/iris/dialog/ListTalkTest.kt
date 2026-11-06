package org.stypox.dicio.iris.dialog

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class ListTalkTest : StringSpec({
    fun lesson(subject: String, start: String, end: String, room: String, teacher: String, mark: String = "REGULAR") =
        Entity("lesson", subject, mapOf("spoken" to subject, "start" to start, "end" to end, "room" to room, "teacher" to teacher, "mark" to mark, "day" to "morgen", "minutes" to "45"))
    val items = listOf(lesson("Biologie", "07:50", "08:35", "C40", "ABC"), lesson("Erdkunde", "08:40", "09:25", "O1.8", "DEF"), lesson("Mathematik", "10:45", "11:30", "O1.6", "GHI"), lesson("Deutsch", "14:00", "14:45", "O1.3", "JKL", "CANCELLED"))
    val list = ShownList("lesson", items, 0)

    "navigation and attribute are read apart" {
        ListTalk.detect("danach die stunde?", items) shouldBe ListTalk.Ask(ListTalk.Nav.After, null)
        ListTalk.detect("und danach?", items) shouldBe ListTalk.Ask(ListTalk.Nav.After, null)
        ListTalk.detect("welcher Raum?", items) shouldBe ListTalk.Ask(null, ListTalk.Attr.ROOM)
        ListTalk.detect("und welcher Raum danach?", items) shouldBe ListTalk.Ask(ListTalk.Nav.After, ListTalk.Attr.ROOM)
        ListTalk.detect("wer unterrichtet Mathe?", items) shouldBe ListTalk.Ask(ListTalk.Nav.Subject("Mathematik"), ListTalk.Attr.TEACHER)
        ListTalk.detect("die dritte Stunde", items) shouldBe ListTalk.Ask(ListTalk.Nav.Ordinal(3), null)
        ListTalk.detect("und die letzte?", items) shouldBe ListTalk.Ask(ListTalk.Nav.Last, null)
        ListTalk.detect("wie lange geht das", items)?.attr shouldBe ListTalk.Attr.LENGTH
        ListTalk.detect("und nach Erdkunde?", items) shouldBe ListTalk.Ask(ListTalk.Nav.AfterSubject("Erdkunde"), null)
    }
    "fresh requests are not hijacked by the list" {
        for (s in listOf("next room", "Where I have to go to the next lesson", "Where I have to go to my next lesson", "wo muss ich jetzt hin", "show me my next room", "welcher Raum ist als nächstes"))
            ListTalk.detect(s, items) shouldBe null
        ListTalk.detect("which room?", items) shouldBe ListTalk.Ask(null, ListTalk.Attr.ROOM)
        ListTalk.detect("welcher Raum ist das", items) shouldBe ListTalk.Ask(null, ListTalk.Attr.ROOM)
    }
    "ordinary sentences are not about the list" {
        ListTalk.detect("wie wird das Wetter morgen", items) shouldBe null
        ListTalk.detect("stell einen Timer auf zehn Minuten", items) shouldBe null
    }
    "targets follow the focus" {
        ListTalk.target(ListTalk.Ask(ListTalk.Nav.After, null), list) shouldBe 1
        ListTalk.target(ListTalk.Ask(ListTalk.Nav.Before, null), list) shouldBe null
        ListTalk.target(ListTalk.Ask(ListTalk.Nav.Last, null), list) shouldBe 3
        ListTalk.target(ListTalk.Ask(ListTalk.Nav.Ordinal(3), null), list) shouldBe 2
        ListTalk.target(ListTalk.Ask(ListTalk.Nav.AfterSubject("Erdkunde"), null), list) shouldBe 2
        ListTalk.target(ListTalk.Ask(null, ListTalk.Attr.ROOM), list) shouldBe 0
    }
    "answers come from the remembered fields" {
        ListTalk.say(items[1], ListTalk.Ask(ListTalk.Nav.After, ListTalk.Attr.ROOM), true) shouldBe "Danach: Erdkunde ist in Raum O1.8."
        ListTalk.say(items[2], ListTalk.Ask(null, ListTalk.Attr.TEACHER), true) shouldContain "GHI"
        ListTalk.say(items[3], ListTalk.Ask(ListTalk.Nav.Last, null), false) shouldContain "cancelled"
        ListTalk.say(items[0], ListTalk.Ask(null, null), true) shouldBe "Biologie morgen von 07:50 bis 08:35, Raum C40, bei ABC."
    }
})
