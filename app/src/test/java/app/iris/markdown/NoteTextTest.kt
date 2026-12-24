package app.iris.markdown

import androidx.compose.ui.text.TextRange
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.CoroutineContext

class NoteTextTest : StringSpec({
    suspend fun note(text: String) = NoteText(reader = Dispatchers.Unconfined).apply { load(text) }
    fun NoteText.checks() = read!!.rows.mapNotNull { it.marker as? Marker.Check }
    fun long(kb: Int, block: (Int) -> String) = buildString { var i = 0; while (length < kb * 1024) append(block(i++)) }

    "a tick changes one character, in every way to write it" {
        val text = "Titel\r\n\r\n- [ ] eins\r\n  1. [x] zwei\n> * [X] drei\n- [ ]"
        val note = note(text)
        note.tick(note.checks()[0]); note.text shouldBe text.replace("[ ] eins", "[x] eins")
        note.tick(note.checks()[1]); note.tick(note.checks()[2]); note.tick(note.checks()[3])
        note.text shouldBe "Titel\r\n\r\n- [x] eins\r\n  1. [ ] zwei\n> * [ ] drei\n- [x]"
        note.checks() shouldContainExactly readMarkdown(note.text).rows.mapNotNull { it.marker as? Marker.Check }
        repeat(4) { note.tick(note.checks()[it]) }
        note.text shouldBe text.replace("[X]", "[x]")
    }
    "a tick on a line that is another one by now changes nothing" {
        val note = note("- [ ] eins\n- [ ] zwei")
        val seen = note.checks()[1]
        note.load("- [ ] neu\n- [ ] eins\n- [ ] zwei")
        note.tick(seen)
        note.text shouldBe "- [ ] neu\n- [ ] eins\n- [ ] zwei"
        note.checks().map { it.content } shouldContainExactly listOf("- [ ] neu", "- [ ] eins", "- [ ] zwei")
        Checks.toggle("- [ ] eins", 5, "- [ ] eins") shouldBe null
        Checks.toggle("Text", 0, "Text") shouldBe null
    }
    "writing begins where it was tapped, and all line breaks stay" {
        val text = "eins\r\nzwei\ndrei\r\n"
        val note = note(text)
        note.write(text.indexOf("drei"))
        val part = note.part!!
        part.field.text.toString() shouldBe "eins\nzwei\ndrei\n"
        part.field.selection shouldBe TextRange(10)
        part.field.edit { replace(10, 10, "neu\n") }
        note.finish()
        note.text shouldBe "eins\r\nzwei\nneu\r\ndrei\r\n"
        note.isWriting shouldBe false
        note.write(); note.part!!.let { it.field.selection.start shouldBe it.field.text.length }
    }
    "a tick beside what is being written stays, and so does what is written" {
        val text = long(40) { "- [ ] Punkt $it mit etwas Text dahinter\n" }
        val note = note(text)
        note.write(20_000)
        val part = note.part!!
        part.field.edit { replace(0, 0, "Neu ") }
        part.takeOver()
        note.tick(note.checks().first()); note.tick(note.checks().last())
        note.isWriting shouldBe true
        note.finish()
        note.text.replace("Neu ", "") shouldBe text.replaceRange(3, 4, "x").let { t -> t.lastIndexOf("[ ]").let { t.replaceRange(it + 1, it + 2, "x") } }
    }
    "of a long note only the surroundings are written, cut between blocks" {
        listOf(
            long(100) { "Absatz $it mit einem Satz, der ein wenig länger ist.\n\n" }, long(100) { "- [ ] Punkt $it\n  - innen\n" }, long(100) { "Zeile $it ohne Leerzeile dazwischen\n" },
            "```\n" + long(100) { "code $it\n" } + "```\n", long(100) { "> Zitat $it\n" },
        ).forEach { text ->
            val read = readMarkdown(text)
            for (place in listOf(0, 3, 50_001, text.length - 1, text.length)) {
                val range = Part.around(read, place)
                withClue("${text.take(12)} at $place: $range") {
                    (place in range.first..range.last + 1) shouldBe true
                    (range.last - range.first) shouldBeLessThan 12_000
                    (range.first == 0 || text[range.first - 1] == '\n') shouldBe true
                    (range.last == text.lastIndex || text[range.last] == '\n') shouldBe true
                }
            }
        }
        Part.around(readMarkdown("kurz"), 2) shouldBe (0 until 4)
        Part.around(readMarkdown(""), 0) shouldBe (0 until 0)
    }
    "marks follow what is typed until it has been read again" {
        val marks = readMarkdown("a **b** c").marks
        fun after(new: String) = Change.between("a **b** c", new, TextRange.Zero).let { c -> marks.first { it.kind == Mark.Kind.Bold }.movedBy(c) }.let { new.substring(it.start, it.end) }
        after("aX **b** c") shouldBe "**b**"
        after("a **bX** c") shouldBe "**bX**"
        after("a **b** cX") shouldBe "**b**"
        after("c") shouldBe ""
    }
    "what is typed or ticked while the note is being read is not lost" {
        var meanwhile: (() -> Unit)? = null
        val reader = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) { block.run(); meanwhile?.also { meanwhile = null }?.invoke() }
        }
        val note = NoteText(reader = reader)
        note.load("- [ ] eins\nzwei")
        meanwhile = { runBlocking { note.tick(note.checks()[0]) } }
        note.write()
        note.latest() shouldBe "- [x] eins\nzwei"
        meanwhile = { note.part!!.field.edit { append(" drei") } }
        note.finish()
        note.isWriting shouldBe false
        note.text shouldBe "- [x] eins\nzwei drei"
        note.read!!.text shouldBe note.text
        meanwhile shouldBe null
    }
    "undo takes back a button and what was written" {
        val note = note("eins")
        note.write()
        val field = note.part!!.field
        note.part!!.change(LineFormat.list("eins", field.selection, LineHead.Kind.Check))
        field.text.toString() shouldBe "- [ ] eins"
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class) field.undoState.undo()
        field.text.toString() shouldBe "eins"
        note.finish(); note.text shouldBe "eins"
    }
})
