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
    "AudD: a success with no result is no match, a result is found, garbage is a response failure" {
        AuddClientForTest.parse("""{"status":"success","result":null}""") shouldBe MusicResult.NoMatch
        (AuddClientForTest.parse("""{"status":"success","result":{"artist":"A","title":"T","song_link":"https://x.example/s"}}""") as MusicResult.Found).track.title shouldBe "T"
        (AuddClientForTest.parse("nope") is MusicResult.Failed) shouldBe true
    }
    "AudD wav header is a valid 16 kHz mono 16-bit header" {
        val wav = AuddClientForTest.wav(ShortArray(100))
        String(wav, 0, 4) shouldBe "RIFF"
        String(wav, 8, 4) shouldBe "WAVE"
        wav.size shouldBe 44 + 200
    }
})
