package app.iris.markdown

import app.iris.markdown.LinkCheck.Ask
import app.iris.markdown.LinkCheck.Open
import app.iris.markdown.LinkCheck.Refuse
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class LinkCheckTest : StringSpec({
    "words, and the address itself, open" {
        listOf(
            "die Seite" to "https://example.org/a", "example.org" to "https://www.example.org/a?b=c", "https://example.org/a…" to "https://example.org/a/b",
            "https://EXAMPLE.org" to "http://example.org", "Version 1.2, siehe Kap. 3" to "https://example.org", "5.6.2026" to "https://example.org",
            "münchen.example" to "https://xn--mnchen-3ya.example/", "ada@example.org" to "mailto:ada@example.org?subject=Hallo", "Ada" to "mailto:ada@example.org",
            "0151 000 111 22" to "tel:+4915100011122", "Anrufen" to "tel:+4915100011122",
        ).forEach { (text, target) -> withClue("$text → $target") { LinkCheck.of(text, target) shouldBe Open(target) } }
    }
    "a text that names another address asks" {
        listOf(
            "example.org" to "https://example.net", "https://example.org/konto" to "https://example.org.example.net/konto", "Zur Bank: www.example.org" to "https://example.net",
            "(example.org)" to "https://example.net", "ada@example.org" to "mailto:eva@example.org", "ada@example.org" to "https://example.org", "example.org" to "tel:+4915100011122",
            "0151 000 111 22" to "tel:+4990000011199", "hier" to "https://example.org@example.net/", "hier" to "https://example.org\\@example.net", "exam\u200Bple.org" to "https://example.org",
            "hier" to "https://example.org/\u202Egpj.exe", "hier" to "https://", "еxample.org" to "https://example.org",
        ).forEach { (text, target) -> withClue("$text → $target") { LinkCheck.of(text, target) shouldBe Ask(target) } }
    }
    "nothing but web pages, mail and telephone numbers" {
        listOf("javascript:alert(1)", "intent://x#Intent;end", "file:///sdcard/a", "content://x", "ftp://example.org", "data:text/html,x", "example.org", "/a", "#a", "", "https\n://example.org", "java\tscript:x", "market://details").forEach {
            withClue(it) { LinkCheck.of("hier", it) shouldBe Refuse }
        }
        LinkCheck.of("hier", "HTTPS://example.org") shouldBe Open("HTTPS://example.org")
    }
})
