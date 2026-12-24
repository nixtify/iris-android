package app.iris.skills

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.ZoneId

class TodoTextTest : StringSpec({
    val berlin = ZoneId.of("Europe/Berlin")

    /** A server's answer with these lines in one to-do. */
    fun answer(vararg lines: String, end: String = "\r\n") = "<d:response><c:calendar-data>BEGIN:VCALENDAR${end}BEGIN:VTODO$end${lines.joinToString(end)}${end}END:VTODO${end}END:VCALENDAR</c:calendar-data></d:response>"
    fun titles(xml: String) = TodoText.parse(xml, berlin).map { it.title }
    fun due(line: String) = TodoText.parse(answer("SUMMARY:Beispiel", line), berlin).single().due

    "what is written is read back the same" {
        for (title in listOf("a\\b", "a;b", "Milch, Brot", "ein \\n als Text", "Pfad C:\\neu", "endet mit \\", "\\\\,;", "x".repeat(299) + ",", "x".repeat(298) + ",\\"))
            titles(answer("SUMMARY:" + TodoText.escape(title))) shouldBe listOf(title)
        titles(answer("SUMMARY:" + TodoText.escape("Milch\nEier"))) shouldBe listOf("Milch Eier")
        TodoText.escape("Milch, Brot; und\nEier") shouldBe "Milch\\, Brot\\; und\\nEier"
    }

    "a long title is cut between two characters" {
        TodoText.escape("x".repeat(299) + ",,") shouldBe "x".repeat(299) + "\\,"
        TodoText.escape("x".repeat(299) + "😀") shouldBe "x".repeat(299)
    }

    "XML entities and folded lines are undone" {
        titles(answer("SUMMARY;LANGUAGE=de:Eier &amp; Käse &lt;frisch&gt;")) shouldBe listOf("Eier & Käse <frisch>")
        titles(answer("SUMMARY:a &amp;lt; b")) shouldBe listOf("a &lt; b")
        titles(answer("SUMMARY:Ein lan", " ger Titel", end = "&#13;\n")) shouldBe listOf("Ein langer Titel")
        titles(answer("SUMMARY;ALTREP=\"https://example.org/a\":Titel")) shouldBe listOf("Titel")
        titles(answer("SUMMARY:x&#9999999;")).single() shouldBe "x&#9999999;"
    }

    "only the to-do's own title counts" {
        val alarm = arrayOf("BEGIN:VALARM", "SUMMARY:Erinnerung", "DUE:20200101", "END:VALARM")
        TodoText.parse(answer("SUMMARY:Müll", *alarm, "DUE;VALUE=DATE:20261224"), berlin) shouldBe listOf(ServerTask("Müll", LocalDate.of(2026, 12, 24)))
        titles(answer("SUMMARY:Eins") + answer("STATUS:NEEDS-ACTION") + answer("SUMMARY:Zwei")) shouldBe listOf("Eins", "Zwei")
        titles("<d:multistatus/>") shouldBe emptyList<String>()
    }

    "the due day is the one in the user's zone" {
        due("DUE;VALUE=DATE:20261224") shouldBe LocalDate.of(2026, 12, 24)
        due("DUE;TZID=Europe/Berlin:20261224T233000") shouldBe LocalDate.of(2026, 12, 24)
        due("DUE:20261224T233000Z") shouldBe LocalDate.of(2026, 12, 25)
        due("DUE:bald") shouldBe null; due("PRIORITY:1") shouldBe null
    }
})
