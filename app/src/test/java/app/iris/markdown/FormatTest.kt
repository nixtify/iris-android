package app.iris.markdown

import androidx.compose.ui.text.TextRange
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

/** `|` is the cursor, `⟦` and `⟧` are the ends of the selection. */
internal fun parsed(marked: String): Pair<String, TextRange> {
    val cursor = marked.indexOf('|')
    if (cursor >= 0) return marked.removeRange(cursor, cursor + 1) to TextRange(cursor)
    val start = marked.indexOf('⟦')
    return marked.replace("⟦", "").replace("⟧", "") to TextRange(start, marked.indexOf('⟧') - 1)
}
internal fun shown(text: String, selection: TextRange) =
    if (selection.collapsed) text.replaceRange(selection.start, selection.start, "|") else text.replaceRange(selection.max, selection.max, "⟧").replaceRange(selection.min, selection.min, "⟦")
internal fun String.after(change: (String, TextRange) -> Change?): String? = parsed(this).let { (text, selection) -> change(text, selection)?.let { shown(it.applyTo(text), it.selection) } }

class FormatTest : StringSpec({
    fun String.bold() = after(WordFormat::bold)
    fun String.italic() = after(WordFormat::italic)
    fun String.heading() = after(LineFormat::heading)
    fun String.check() = after { t, s -> LineFormat.list(t, s, LineHead.Kind.Check) }
    fun String.bullet() = after { t, s -> LineFormat.list(t, s, LineHead.Kind.Bullet) }
    fun String.number() = after { t, s -> LineFormat.list(t, s, LineHead.Kind.Number) }
    fun String.indent() = after(LineFormat::indent)
    fun String.enter() = after { t, s -> LineFormat.enter(t, s.start) }
    fun String.back() = after { t, s -> LineFormat.backspace(t, s.start) }

    "bold with a selection, there and back" {
        "Am ⟦14. Januar⟧ früh".bold() shouldBe "Am **⟦14. Januar⟧** früh"
        "Am **⟦14. Januar⟧** früh".bold() shouldBe "Am ⟦14. Januar⟧ früh"
        "Am ⟦**14. Januar**⟧ früh".bold() shouldBe "Am ⟦14. Januar⟧ früh"
        // spaces at the ends stay outside, or the signs would not count
        "Am⟦ 14. ⟧früh".bold() shouldBe "Am⟦ **14.** ⟧früh"
        "⟦eins **zwei** drei⟧".bold() shouldBe "**⟦eins zwei drei⟧**"
        "**eins**⟦zwei⟧".bold() shouldBe "**eins⟦zwei⟧**"
    }
    "bold over several lines leaves the signs of the lines alone" {
        "- [ ] ⟦eins\n- [x] zwei\n\ndrei⟧".bold() shouldBe "- [ ] **⟦eins**\n- [x] **zwei**\n\n**drei⟧**"
        "- [ ] **⟦eins**\n- [x] **zwei**\n\n**drei⟧**".bold() shouldBe "- [ ] ⟦eins\n- [x] zwei\n\ndrei⟧"
        "⟦# Kopf⟧".bold() shouldBe "⟦# **Kopf⟧**"
    }
    "bold words that go over a line break lose nothing" {
        "⟦Milch **und\nBrot** kaufen⟧".bold() shouldBe "**⟦Milch und\nBrot kaufen⟧**"
        "**⟦Milch und\nBrot kaufen⟧**".bold() shouldBe "⟦Milch und\nBrot kaufen⟧"
        "⟦Milch *und\nBrot* kaufen⟧".italic() shouldBe "*⟦Milch und\nBrot kaufen⟧*"
        "⟦**a\nb** c⟧\nd".bold() shouldBe "**⟦a\nb c⟧**\nd"
        "⟦eins **zwei\ndrei** vier **fünf\nsechs** sieben\nacht⟧".bold() shouldBe "**⟦eins zwei\ndrei vier fünf\nsechs sieben**\n**acht⟧**"
        "- a ⟦**b\n  c** d\n- e⟧".bold() shouldBe "- a **⟦b\n  c d**\n- **e⟧**"
    }
    "bold without a selection: for what comes, for the word, and off again" {
        "Am | früh".bold() shouldBe "Am **|** früh"
        "Am **|** früh".bold() shouldBe "Am | früh"
        "Am **vier|** früh".bold() shouldBe "Am **vier**| früh"
        "Am **vi|er** früh".bold() shouldBe "Am vi|er früh"
        "Am vi|er früh".bold() shouldBe "Am **vi|er** früh"
        "|".bold() shouldBe "**|**"
    }
    "italic and bold do not get in each other's way" {
        "⟦a⟧".italic() shouldBe "*⟦a⟧*"
        "*⟦a⟧*".bold() shouldBe "***⟦a⟧***"
        "***⟦a⟧***".italic() shouldBe "**⟦a⟧**"
        "***⟦a⟧***".bold() shouldBe "*⟦a⟧*"
        "**⟦a⟧**".italic() shouldBe "***⟦a⟧***"
        "_⟦a⟧_".italic() shouldBe "⟦a⟧"
    }
    "signs that do not count are taken away and not doubled" {
        "**⟦\"a\"⟧**b".bold() shouldBe "⟦\"a\"⟧b"
    }
    "a heading goes through its three sizes" {
        "Te|xt".heading() shouldBe "# Te|xt"
        "# Te|xt".heading() shouldBe "## Te|xt"
        "## Te|xt".heading() shouldBe "### Te|xt"
        "### Te|xt".heading() shouldBe "Te|xt"
        "##### Te|xt".heading() shouldBe "Te|xt"
        "|".heading() shouldBe "# |"
        "- [ ] Te|xt".heading() shouldBe "# Te|xt"
        "⟦a\n\n## b⟧\nc".heading() shouldBe "⟦# a\n\n# b⟧\nc"
    }
    "each kind of list, on and off, over all lines" {
        "⟦eins\nzwei⟧\ndrei".check() shouldBe "⟦- [ ] eins\n- [ ] zwei⟧\ndrei"
        "⟦- [ ] eins\n- [x] zwei⟧\ndrei".check() shouldBe "⟦eins\nzwei⟧\ndrei"
        "⟦- [x] fertig\n- offen\nText⟧".check() shouldBe "⟦- [x] fertig\n- [ ] offen\n- [ ] Text⟧"
        "- [x] ei|ns".bullet() shouldBe "- ei|ns"
        "* ei|ns".check() shouldBe "* [ ] ei|ns"
        "⟦eins\n\n- zwei\n## drei⟧".number() shouldBe "⟦1. eins\n\n2. zwei\n3. drei⟧"
        "1. a\nb|".number() shouldBe "1. a\n2. b|"
        "|".check() shouldBe "- [ ] |"
        "- [ ] |".check() shouldBe "|"
        "> Zi|tat".bullet() shouldBe "> - Zi|tat"
        // a selection that ends at the beginning of a line does not mean that line
        "⟦eins\n⟧zwei".bullet() shouldBe "⟦- eins\n⟧zwei"
    }
    "an item that becomes text does not belong to the item above" {
        "- a\n- b|\n- c".bullet() shouldBe "- a\n\nb|\n- c"
        readMarkdown("- a\n\nb\n- c").rows.map { it.indent } shouldBe listOf(1, 0, 1)
    }
    "what is in an item stays in it when its sign gets wider or goes" {
        "a|\n".bullet() shouldBe "- a|\n"
        "- a|\n  - b\n    - c\n- d".number() shouldBe "1. a|\n   - b\n     - c\n- d"
        "- a|\n  - b\n\nText".bullet() shouldBe "a|\n- b\n\nText"
    }
    "indenting goes one step deeper, then back" {
        "- a\n- b|".indent() shouldBe "- a\n  - b|"
        "- a\n  - b|".indent() shouldBe "- a\n- b|"
        "1. a\n2. b|".indent() shouldBe "1. a\n   1. b|"
        "- a\n  - b\n- c|\n  - d".indent() shouldBe "- a\n  - b\n  - c|\n    - d"
        "- [ ] a\n⟦- [ ] b\n- [ ] c⟧".indent() shouldBe "- [ ] a\n⟦  - [ ] b\n  - [ ] c⟧"
        "- a|".indent() shouldBe null
        "Te|xt".indent() shouldBe null
        readMarkdown("1. a\n   1. b").rows.map { it.indent } shouldBe listOf(1, 2)
    }
    "enter goes on with the list" {
        "- a|".enter() shouldBe "- a\n- |"
        "  - [x] a| b".enter() shouldBe "  - [x] a\n  - [ ] |b"
        "9. a|\n10. b\n11. c\n\nText".enter() shouldBe "9. a\n10. |\n11. b\n12. c\n\nText"
        "1. a|\n   - x\n2. b\n5. c".enter() shouldBe "1. a\n2. |\n   - x\n3. b\n5. c"
        "> a|".enter() shouldBe "> a\n> |"
        "> - a|".enter() shouldBe "> - a\n> - |"
        "Text|".enter() shouldBe null
        "# Kopf|".enter() shouldBe null
        "|- a".enter() shouldBe null
        "```\n- a|\n```".enter() shouldBe null
    }
    "enter in an empty item ends the list" {
        "- a\n- |".enter() shouldBe "- a\n\n|"
        "- [ ] a\n- [ ] |\n\nText".enter() shouldBe "- [ ] a\n\n|\n\nText"
        "- a\n  - b\n  - |".enter() shouldBe "- a\n  - b\n- |"
        "1. a\n   - |".enter() shouldBe "1. a\n2. |"
        "- |".enter() shouldBe "|"
        "> a\n> |".enter() shouldBe "> a\n\n|"
        "> - a\n> - |".enter() shouldBe "> - a\n> |"
    }
    "backspace behind a sign takes the whole sign" {
        "- [ ] |a".back() shouldBe "|a"
        "  - [x] |".back() shouldBe "|"
        "## |a".back() shouldBe "|a"
        "> - |a".back() shouldBe "> |a"
        "- [ ] a|".back() shouldBe null
        "-|".back() shouldBe null
        "```\n- |\n```".back() shouldBe null
    }
})
