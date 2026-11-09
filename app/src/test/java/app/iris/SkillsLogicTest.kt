package app.iris

import app.iris.skills.CalDavTasks
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.music.AuddClientForTest
import org.stypox.dicio.iris.music.MusicResult

class SkillsLogicTest : StringSpec({
    "CalDAV text is escaped for iCalendar" {
        CalDavTasks.escape("Milch, Brot; und\nEier") shouldBe "Milch\\, Brot\\; und\\nEier"
    }
    "CalDAV titles are read from a REPORT answer, unescaped" {
        val xml = "<d:response><c:calendar-data>BEGIN:VTODO\r\nSUMMARY:Milch\\, Brot\r\nSTATUS:NEEDS-ACTION\r\nEND:VTODO</c:calendar-data></d:response>" +
            "<d:response><c:calendar-data>BEGIN:VTODO\r\nSUMMARY;LANGUAGE=de:Eier &amp; Käse\r\nEND:VTODO</c:calendar-data></d:response>"
        CalDavTasks.parseTitles(xml) shouldBe listOf("Milch, Brot", "Eier & Käse")
    }
})
