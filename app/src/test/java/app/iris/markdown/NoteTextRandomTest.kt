package app.iris.markdown

import androidx.compose.ui.text.TextRange
import app.iris.ui.markdown.FormatTool
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers

/** Opens notes full of odd things, changes them in one place, and compares everything around that place byte by byte. */
class NoteTextRandomTest : StringSpec({
    fun String.plain() = replace("\r\n", "\n")
    /** Where the character at [place] of [plain] stands in this text. */
    fun String.placeOf(place: Int): Int { var at = 0; var left = place; while (left > 0) { at += if (startsWith("\r\n", at)) 2 else 1; left-- }; return at }

    "writing in one place keeps every other byte" {
        val texts = Texts(seed = 7)
        val random = texts.random
        repeat(4_000) { round ->
            // a note has one kind of line break; one in four mixes them, and there a new one may change places with its neighbour
            val mixed = round % 4 == 0
            val text = texts.next(if (round % 40 < 2) 900 else random.nextInt(12)).let { t -> if (mixed) t else t.plain().replace('\r', '\n').let { if (round % 2 == 0) it else it.replace("\n", "\r\n") } }
            val note = NoteText(reader = Dispatchers.Unconfined).apply { load(text) }
            note.write(random.nextInt(text.length + 1))
            var expected = text
            repeat(3) {
                val part = note.part!!
                val field = part.field.text.toString()
                val a = random.nextInt(field.length + 1)
                val b = (a + random.nextInt(6)).coerceAtMost(field.length)
                val new = texts.next(1).plain().replace('\r', '\n')
                val change = if (random.nextBoolean()) Change(a, b, new, TextRange(a + new.length)) else FormatTool.entries.random(random).change(field, TextRange(a, b)) ?: return@repeat
                part.change(change); part.takeOver()
                val before = expected
                val start = part.start + before.substring(part.start).placeOf(change.start)
                val end = part.start + before.substring(part.start).placeOf(change.end)
                expected = note.text
                withClue("$change in\n$before\ngives\n$expected") {
                    part.field.text.toString() shouldBe change.applyTo(field)
                    if (!mixed) {
                        expected.startsWith(before.substring(0, start)) shouldBe true
                        expected.endsWith(before.substring(end)) shouldBe true
                    }
                    // to a reader \r alone ends a line too
                    expected.plain().replace('\r', '\n') shouldBe before.plain().let { p -> val from = before.substring(0, part.start).plain().length; change.copy(start = change.start + from, end = change.end + from).applyTo(p) }.replace('\r', '\n')
                }
            }
            note.finish()
            note.text shouldBe expected
        }
    }
    "opening and closing changes nothing" {
        val texts = Texts(seed = 11)
        repeat(4_000) {
            val text = texts.next()
            val note = NoteText(reader = Dispatchers.Unconfined).apply { load(text) }
            note.write(texts.random.nextInt(text.length + 1)); note.finish()
            note.text shouldBe text
        }
    }
    "each box ticks its own line and nothing else" {
        val texts = Texts(seed = 5)
        repeat(4_000) {
            val text = texts.next()
            val note = NoteText(reader = Dispatchers.Unconfined).apply { load(text) }
            for (check in note.read!!.rows.mapNotNull { it.marker as? Marker.Check }) {
                val before = note.text
                note.tick(check)
                withClue("$check in\n$before\ngives\n${note.text}") {
                    before.indices.filter { before[it] != note.text[it] }.map { before.substring(it - 1, it + 2) to note.text[it] }.single() shouldBe if (check.done) "[${check.content.substringAfter('[')[0]}]" to ' ' else "[ ]" to 'x'
                    readMarkdown(note.text).rows shouldBe note.read!!.rows
                }
            }
        }
    }
    "all that was selected is bold or italic afterwards, also when it was in part, over any lines" {
        val texts = Texts(seed = 13)
        repeat(6_000) {
            val text = texts.plainWords()
            for ((tool, kind) in listOf(FormatTool.Bold to Mark.Kind.Bold, FormatTool.Italic to Mark.Kind.Italic)) {
                val new = tool.change(text, TextRange(0, text.length))!!.applyTo(text)
                fun marked(t: String) = readMarkdown(t).marks.filter { it.kind == kind }.let { marks -> t.indices.filter { t[it].isLetter() }.map { at -> marks.any { at in it.start until it.end } } }
                val before = marked(text)
                // two bold words next to each other may first become one
                withClue("$tool on\n$text\ngives\n$new") { marked(new).distinct() shouldBeIn if (false in before) listOf(listOf(true)) else listOf(listOf(true), listOf(false)) }
            }
        }
    }
    "every button does something sensible anywhere: nothing written is lost" {
        val texts = Texts(seed = 3)
        fun words(s: String) = s.filter { it.isLetter() || it.isSurrogate() }
        repeat(6_000) {
            val text = (if (it % 2 == 0) texts.next() else texts.words()).plain().replace('\r', '\n')
            val a = texts.random.nextInt(text.length + 1); val b = texts.random.nextInt(text.length + 1)
            for (tool in FormatTool.entries) {
                val change = tool.change(text, TextRange(a, b)) ?: continue
                val new = change.applyTo(text)
                withClue("$tool at $a..$b in\n$text\ngives\n$new") {
                    // the x of a tick may go with its box
                    words(new).filter { it != 'x' && it != 'X' } shouldBe words(text).filter { it != 'x' && it != 'X' }
                    (change.selection.min >= 0 && change.selection.max <= new.length) shouldBe true
                }
            }
            // a tick that is there stays, unless its box goes
            LineFormat.list(text, TextRange(a, b), LineHead.Kind.Check).applyTo(text).let { new -> if (new.count { c -> c == '[' } >= text.count { c -> c == '[' }) withClue("$text\ngives\n$new") { Regex("\\[[xX]]").findAll(new).count() shouldBe Regex("\\[[xX]]").findAll(text).count() } }
            LineFormat.enter(text, a)?.let { words(it.applyTo(text)).filter { c -> c != 'x' && c != 'X' } shouldBe words(text).filter { c -> c != 'x' && c != 'X' } }
        }
    }
})
