package app.iris.skills

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.untis.UntisParse

class UntisMessagesTest : StringSpec({
    "markup and entities in a message are shown as plain text" {
        UntisParse.plain("<p>Elternbrief&nbsp;&amp; Termine</p><p>Klasse 7b&#228;</p>") shouldBe "Elternbrief & Termine Klasse 7bä"
        UntisParse.plain("Wandertag &#x1F600; am&nbsp;Freitag<br/>Treffpunkt 8:00") shouldBe "Wandertag \uD83D\uDE00 am Freitag Treffpunkt 8:00"
    }
    "unknown entities and plain text stay as they are, blanks collapse" {
        UntisParse.plain("Preis &foo; 5 &euro;") shouldBe "Preis &foo; 5 €"
        UntisParse.plain("  zwei   Wörter\r\n  ") shouldBe "zwei Wörter"
    }
    "an inbox answer with markup gives readable subjects and previews" {
        val json = """{"incomingMessages":[{"subject":"<b>Elternabend</b>&nbsp;7a","sender":{"displayName":"Frau M&uuml;ller"},"sentDateTime":"2026-11-17T08:30:00","contentPreview":"<p>Liebe Eltern,&nbsp;wir laden ein&hellip;</p>","isRead":false}]}"""
        val m = UntisParse.messages(UntisParse.root(json)).single()
        m.subject shouldBe "Elternabend 7a"
        m.sender shouldBe "Frau Müller"
        m.preview shouldBe "Liebe Eltern, wir laden ein…"
        m.unread shouldBe true
    }
})
