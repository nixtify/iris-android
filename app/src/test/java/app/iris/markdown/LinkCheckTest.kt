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
            "+49 151 00011122" to "tel:0049151-00011122", "Praxis 2" to "tel:110", "110" to "tel:110",
            "Nummer 4711234567, am 05.06.2026" to "https://example.org", "z.B. hier u.a." to "https://example.org", "▶️ Film 👩‍👩‍👧" to "https://example.org",
            "Unser Code (https://github.com/firma/app)." to "https://github.com/firma/app/issues", "example.org/a%20b" to "https://example.org/a b",
            "[example.org]" to "https://example.org/", "example.org/a" to "https://example.org/a/.b..c/d?e=/../f", "192.168.178.1:8123" to "http://192.168.178.1:8123/", "https://example.org/@ada" to "https://example.org/@ada",
            "https://example.org/a(b)" to "https://example.org/a(b)",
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
    "an address is found next to other characters, and in other forms" {
        val nbsp = "\u00A0"
        listOf(
            "Login:bank.example", "Login:https://bank.example", "[bank.example]", "{bank.example}", "‚bank.example‘", "→bank.example", "🔒bank.example", "Bank/bank.example", "bank.example–Login",
            "bank.example-Login", "bank.example…", "bank.example|Login", "url=bank.example", "bank.example's Seite", "Weiter zu${nbsp}bank.example", "zu\u202Fbank.example", "bank。example", "ｂａｎｋ.example",
            "mu\u0308nchen.example", "bank\uFE0E.example", "ba\u034Fnk.example", "bank\uDB40\uDC61.example", "bank.example\u2800", "192.168.178.1", "http://192.168.178.1", "localhost:8080", "http://router/",
            "bank.example:443", "https:/bank.example", "Mail:ada@bank.example", "an${nbsp}ada@bank.example", "[ada@bank.example]", "0151 000 111 22", "+49 151 00011122", "evil.example, bank.example",
        ).forEach { withClue(LinkCheck.visible(it)) { LinkCheck.of(it, "https://evil.example/x") shouldBe Ask("https://evil.example/x") } }
    }
    "another place on the same host asks" {
        listOf(
            "https://github.com/firma/app" to "https://github.com/angreifer/app", "example.org/konto" to "https://example.org/loeschen?alles=1", "https://example.org/a" to "https://example.org/ab",
            "https://github.com/firma/app" to "https://github.com/firma/app/../../angreifer/app", "https://github.com/firma/app" to "https://github.com/firma/app/%2e%2E/.%2e/angreifer/app",
            "https://github.com/firma/app" to "https://github.com/firma/app/%zz/%2e%2e/%2e%2e/%2e%2e/angreifer/app", "example.org/a" to "https://example.org/a/./b", "hier" to "https://example.org/a/..",
            "https://example.org/?q=1" to "https://example.org/?q=2", "https://example.org" to "https://example.org:8443/x",
        ).forEach { (text, target) -> withClue("$text → $target") { LinkCheck.of(text, target) shouldBe Ask(target) } }
    }
    "a number that is another one, or more than a number, asks" {
        listOf(
            "110" to "tel:+499001234567", "Notruf 112" to "tel:0900123456", "0151 000 111 22" to "tel:010330015100011122", "hier" to "tel:**21*0900123456%23", "hier" to "tel:*%2306%23",
            "hier" to "tel:%2A%2A21%2A0900123456%23", "0151 000 111 22" to "tel:15100011122", "ada@example.org" to "tel:110",
            "hier" to "mailto:ada@example.org?subject=x&bcc=eva@example.net", "hier" to "mailto:?to=eva@example.net", "Mail:ada@example.org" to "mailto:eva@example.net", "ada@example.org" to "mailto:ada@example.org,eva@example.net",
        ).forEach { (text, target) -> withClue("$text → $target") { LinkCheck.of(text, target) shouldBe Ask(target) } }
        LinkCheck.visible("a\uDB40\uDC61\u200B") shouldBe "a\\uE0061\\u200B"
    }
    "nothing but web pages, mail and telephone numbers" {
        listOf("javascript:alert(1)", "intent://x#Intent;end", "file:///sdcard/a", "content://x", "ftp://example.org", "data:text/html,x", "example.org", "/a", "#a", "", "https\n://example.org", "java\tscript:x", "market://details").forEach {
            withClue(it) { LinkCheck.of("hier", it) shouldBe Refuse }
        }
        LinkCheck.of("hier", "HTTPS://example.org") shouldBe Open("HTTPS://example.org")
    }
})
