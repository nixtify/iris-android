package app.iris.markdown

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class MarkdownReaderRandomTest : StringSpec({
    "whatever is typed, all of it is shown or is a sign, and stands where it says" {
        val texts = Texts(seed = 23)
        repeat(20_000) {
            val text = texts.next()
            withClue(text) {
                val read = readMarkdown(text)
                read.text shouldBe text
                val seen = BooleanArray(text.length)
                for (row in read.rows) {
                    val shown = row.body.shown ?: continue
                    shown.text.forEachIndexed { i, c ->
                        val at = shown.placeOf(i)
                        if (text[at] != '\r') c shouldBe text[at]
                        (at in row.start until row.end) shouldBe true
                        seen[at] shouldBe false
                        seen[at] = true
                    }
                    shown.looks.all { it.start < it.end && it.end <= shown.text.length } shouldBe true
                }
                read.marks.filter { it.kind == Mark.Kind.Sign || it.kind == Mark.Kind.Number || it.kind is Mark.Kind.Box }.forEach { m -> for (i in m.start until m.end) seen[i] = true }
                read.marks.all { it.start < it.end && it.end <= text.length } shouldBe true
                text.indices.filter { !seen[it] && !text[it].isWhitespace() }.map { "$it ${text[it]}" }.shouldBeEmpty()
            }
        }
    }
})
