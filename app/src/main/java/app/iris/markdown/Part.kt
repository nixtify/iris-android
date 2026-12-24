package app.iris.markdown

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange

/**
 * The part of a note that is being written, from [start] to [end] of the note as it was read. A text field lays out all of its text
 * with every character (about 0.6 ms per KB on a computer, more on a phone), so of a long note only the surroundings of the cursor are in it.
 */
internal class Part(val start: Int, val end: Int, typed: String, cursor: Int, marks: Markdown, private val windowsBreaks: Boolean) {
    /** What this part of the note is now, with its own line breaks. */
    var typed by mutableStateOf(typed)
        private set
    /** The field knows \n only. */
    val field = TextFieldState(typed.replace("\r\n", "\n"), TextRange(plainPlace(typed, cursor)))
    private var known = field.text.toString()
    /** What the text in the field was read as last. It may lag behind by some characters ([Mark.movedTo]). */
    var read by mutableStateOf(marks)

    /** Takes over what was written in the field. Only the place that differs is replaced, so all else keeps every byte. */
    fun takeOver(): String {
        val now = field.text.toString()
        if (now != known) {
            val change = Change.between(known, now, TextRange.Zero)
            val new = if (windowsBreaks) change.text.replace("\n", "\r\n") else change.text
            val (start, end) = typedPlace(change.start) to typedPlace(change.end)
            // an old line break of \r alone must not become one with the \n that now follows it
            val apart = if (typed.getOrNull(start - 1) == '\r' && (new + typed.substring(end)).startsWith('\n')) "\r" else ""
            typed = typed.replaceRange(start, end, apart + new)
            known = now
        }
        return typed
    }

    private fun plainPlace(typed: String, place: Int) = place - (0 until place).count { typed[it] == '\r' && typed.getOrNull(it + 1) == '\n' }

    /** Where the character at [place] of the field stands in [typed]; a line break of two characters is one in the field. */
    private fun typedPlace(place: Int): Int {
        var at = 0
        repeat(place) { at += if (typed.startsWith("\r\n", at)) 2 else 1 }
        return at
    }

    /** Where the cursor stands in [typed]. */
    fun cursor(): Int { takeOver(); return typedPlace(field.selection.max) }

    fun change(change: Change) = field.edit {
        if (change.start != change.end || change.text.isNotEmpty()) replace(change.start, change.end, change.text)
        selection = change.selection
    }

    /** Ticks the box in the field that ends at [at]. The cursor stays where it is. */
    fun tick(at: Int) {
        val text = field.text.toString()
        val line = text.substring(0, at.coerceAtMost(text.length)).count { it == '\n' }
        Checks.toggle(text, line, text.lineAt(text.lastIndexOf('\n', at - 1) + 1))?.let { change(it.copy(selection = field.selection)) }
    }

    companion object {
        /** Up to here a note is written as a whole. */
        const val WHOLE = 12_000
        /** About this much of a longer one is. */
        const val SOME = 8_000

        /** The part of the note around [place]: whole blocks and list items, as long as they are not too long themselves. */
        fun around(note: Markdown, place: Int): IntRange {
            val text = note.text
            if (text.length <= WHOLE) return 0 until text.length
            fun lineStart(at: Int) = text.lastIndexOf('\n', at - 1) + 1
            val blocks = note.rows.filter { it.quotes == 0 && !it.continues && (it.indent == 0 || it.indent == 1 && it.marker != null) }.map { lineStart(it.start) }.distinct()
            // one endless block is cut where it is cut to be shown
            val pieces by lazy { note.rows.map { lineStart(it.start) }.distinct().sorted() }
            fun around(cuts: List<Int>) = (cuts.lastOrNull { it <= place } ?: 0) to (cuts.firstOrNull { it > place } ?: text.length)
            val cuts = if (around(blocks).let { (from, to) -> to - from > SOME }) pieces else blocks
            var (start, end) = around(cuts)
            while (true) {
                val before = cuts.lastOrNull { it < start } ?: 0
                val after = cuts.firstOrNull { it > end } ?: text.length
                val down = end < text.length && after - start <= SOME
                val up = start > 0 && end - before <= SOME
                if (down && (!up || end - place <= place - start)) end = after else if (up) start = before else break
            }
            // The line breaks before the next block stay with it: what is typed at the end of the field must not run into it.
            if (end < text.length) while (end > start && text[end - 1] in "\r\n") end--
            return start until end
        }
    }
}

/** The marks of [text], the text of the field by now. */
internal fun Part.marksOf(text: String): List<Mark> = if (read.text == text) read.marks else {
    val change = Change.between(read.text, text, TextRange.Zero)
    read.marks.map { it.movedBy(change) }.filter { it.end > it.start }
}

/** Where this mark stands after [change]. */
internal fun Mark.movedBy(change: Change): Mark {
    val by = change.text.length - (change.end - change.start)
    fun moved(at: Int) = when { at <= change.start -> at; at >= change.end -> at + by; else -> change.start }
    return copy(start = moved(start), end = moved(end))
}
