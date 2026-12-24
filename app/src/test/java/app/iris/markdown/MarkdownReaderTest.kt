package app.iris.markdown

import app.iris.markdown.Look.Bold
import app.iris.markdown.Look.Code
import app.iris.markdown.Look.Italic
import app.iris.markdown.Look.Link
import app.iris.markdown.Look.Struck
import app.iris.markdown.Marker.Bullet
import app.iris.markdown.Marker.Check
import app.iris.markdown.Marker.Number
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeout

internal val Body.shown: Shown? get() = when (this) {
    is Body.Words -> shown
    is Body.Code -> shown
    is Body.Typed -> shown
    Body.Line -> null
}

class MarkdownReaderTest : StringSpec({
    /** Marker, depth and text of each row. */
    fun rows(text: String) = readMarkdown(text).rows.map { r ->
        val marker = when (val m = r.marker) { null -> ""; Bullet -> "• "; is Number -> m.text + " "; is Check -> if (m.done) "[x] " else "[ ] " }
        ">".repeat(r.quotes) + "  ".repeat(r.indent) + marker + (r.body.shown?.text ?: "———")
    }
    fun looks(text: String) = readMarkdown(text).rows.flatMap { r -> r.body.shown!!.let { s -> s.looks.map { s.text.substring(it.start, it.end) to it.look } } }

    "lists to tick are read with every sign, number and depth" {
        rows("- [ ] offen\n- [x] fertig\n* [X] groß\n+ [ ] plus") shouldContainExactly listOf("  [ ] offen", "  [x] fertig", "  [x] groß", "  [ ] plus")
        rows("- [ ] a\n  - [x] b\n    - [ ] c\n- [ ] d") shouldContainExactly listOf("  [ ] a", "    [x] b", "      [ ] c", "  [ ] d")
        rows("1. [ ] eins\n2. [x] zwei") shouldContainExactly listOf("  [ ] eins", "  [x] zwei")
        rows("> - [ ] im Zitat") shouldContainExactly listOf(">  [ ] im Zitat")
        rows("- [ ]\n- [x] ") shouldContainExactly listOf("  [ ] ", "  [x] ")
    }
    "what only looks like a box is text" {
        rows("[ ] ohne Punkt") shouldContainExactly listOf("[ ] ohne Punkt")
        rows("- []\n- [  ] zwei\n- Text [x] mitten") shouldContainExactly listOf("  • []", "  • [  ] zwei", "  • Text [x] mitten")
        rows("- [x]leer") shouldContainExactly listOf("- [x]leer")
    }
    "a box knows its line and what stood there" {
        readMarkdown("Titel\r\n\r\n- [ ] a\r\n  - [x] ü😀\r\n").rows.mapNotNull { it.marker as? Check } shouldContainExactly
            listOf(Check(false, 2, "- [ ] a"), Check(true, 3, "  - [x] ü😀"))
    }
    "lists count on from their first number, whatever was typed" {
        rows("3. drei\n3. vier\n9. fünf") shouldContainExactly listOf("  3. drei", "  4. vier", "  5. fünf")
        rows("1) eins\n2) zwei") shouldContainExactly listOf("  1) eins", "  2) zwei")
        rows("- a\n  1. b\n     - c\n\n  noch a\n- d") shouldContainExactly listOf("  • a", "    1. b", "      • c", "  noch a", "  • d")
        rows("- - a") shouldContainExactly listOf("  • ", "    • a")
    }
    "headings, lines, quotes and paragraphs" {
        rows("# Eins\nText\nzweite Zeile\n\n---\n## Zwei ##\n> Zitat\n> weiter\n>> innen") shouldContainExactly
            listOf("Eins", "Text\nzweite Zeile", "———", "Zwei", ">Zitat\nweiter", ">>innen")
        readMarkdown("# a\n###### b\nc\n===\nd\n---").rows.map { (it.body as Body.Words).heading } shouldContainExactly listOf(1, 6, 1, 2)
        // the beginning of a list, not a heading
        rows("Text\n- ") shouldContainExactly listOf("Text", "  • ")
        rows("#kein Kopf") shouldContainExactly listOf("#kein Kopf")
    }
    "bold, italic, struck and code, one in the other" {
        looks("**fett** *kursiv* ~~weg~~ `**code**` ***beides***") shouldContainExactly
            listOf("fett" to Bold, "kursiv" to Italic, "weg" to Struck, "**code**" to Code, "beides" to Bold, "beides" to Italic)
        looks("5 * 3 * 2 und snake_case_name") shouldContainExactly emptyList()
        rows("""\*kein\* Stern, C:\Ordner""") shouldContainExactly listOf("""*kein* Stern, C:\Ordner""")
    }
    "code stays as it was typed, without its fences" {
        rows("```kotlin\nval a = 1\n\n  b *c*\n```\nText") shouldContainExactly listOf("val a = 1\n\n  b *c*", "Text")
        rows("    vier\n      sechs") shouldContainExactly listOf("vier\n  sechs")
        rows("- Punkt\n  ```\n  code\n    innen\n  ```") shouldContainExactly listOf("  • Punkt", "  code\n  innen")
        rows("```\nohne Ende") shouldContainExactly listOf("ohne Ende")
    }
    "links have a text and a target" {
        looks("[Seite](https://example.org) <https://example.org/a> www.example.org <ada@example.org>") shouldContainExactly listOf(
            "Seite" to Link("https://example.org"), "https://example.org/a" to Link("https://example.org/a"),
            "www.example.org" to Link("https://www.example.org"), "ada@example.org" to Link("mailto:ada@example.org"),
        )
        looks("[hier][Ziel] und [Ziel]\n\n[ziel]: <https://example.org/x>") shouldContainExactly
            listOf("hier" to Link("https://example.org/x"), "Ziel" to Link("https://example.org/x"))
        // without a text or a target it stays as it is
        rows("[](https://example.org) [nirgends] [leer]()") shouldContainExactly listOf("[](https://example.org) [nirgends] [leer]()")
    }
    "tables, images and HTML are only text" {
        rows("| a | b |\n|---|---|\n| 1 | 2 |") shouldContainExactly listOf("| a | b |\n|---|---|\n| 1 | 2 |")
        rows("![Bild](https://example.org/a.png) und <b>dick</b>") shouldContainExactly listOf("![Bild](https://example.org/a.png) und <b>dick</b>")
        rows("<script>\nalert(1)\n</script>") shouldContainExactly listOf("<script>\nalert(1)\n</script>")
        looks("![Bild](https://example.org/a.png) <img src=x> <b>dick</b>") shouldContainExactly emptyList()
    }
    "each character knows where it stands" {
        val text = "- [ ] **Ü** und\r\n  [Seite](https://example.org)"
        val shown = readMarkdown(text).rows.single().body.shown!!
        shown.text shouldBe "Ü und \nSeite"
        shown.text.indices.map { shown.placeOf(it) } shouldContainExactly listOf(8, 11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 24)
        shown.placeOf(99) shouldBe text.length
    }
    "endless nesting is text and does not take long" {
        listOf(">".repeat(100_000), "- ".repeat(50_000), "1. ".repeat(30_000), "[".repeat(100_000), "**a ".repeat(25_000), "*".repeat(100_000), "[a](".repeat(25_000), "`".repeat(99_999), "> ".repeat(39) + "a\n").forEach {
            // far above what it takes (under 0.2 s), so that only a reader that hangs fails here
            withTimeout(10_000) { runInterruptible(Dispatchers.Default) { readMarkdown(it) } }.rows.last().end shouldBeLessThanOrEqual it.length
        }
    }
})
