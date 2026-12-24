package app.iris.markdown

import androidx.compose.ui.text.TextRange

/**
 * Headings, lists and indentation: what applies to whole lines. A button acts on every line the selection touches, and the same button
 * takes it back. Texts here have \n as their only line break.
 */
internal object LineFormat {
    private class Line(val start: Int, val text: String) {
        val head = LineHead.of(text)
        val content get() = text.substring(head.length)
        val isBlank get() = text.isBlank()
    }

    private fun lines(text: String): List<Line> {
        var at = 0
        return text.split('\n').map { line -> Line(at, line).also { at += line.length + 1 } }
    }

    /** The lines [selection] touches. One that is only touched at its beginning is not meant. */
    private fun touched(lines: List<Line>, selection: TextRange): IntRange {
        val first = lines.indexOfLast { it.start <= selection.min }
        val last = lines.indexOfLast { it.start < selection.max }.coerceAtLeast(first)
        return first..last
    }

    fun kindAt(text: String, selection: TextRange): LineHead.Kind? = lines(text).let { it[touched(it, selection).first].head.kind }

    /** Goes through the three sizes and back to ordinary text. */
    fun heading(text: String, selection: TextRange): Change {
        val lines = lines(text)
        val touched = touched(lines, selection)
        val lead = touched.firstOrNull { !lines[it].isBlank } ?: touched.first
        val level = if (lines[lead].head.level >= 3) 0 else lines[lead].head.level + 1
        return rewrite(text, lines, touched, selection) { line, _ -> LineHead(line.head.quote, "", if (level == 0) "" else "#".repeat(level) + " ", "") }
    }

    /** Makes list items of [kind], or ordinary lines when all of them are that already. A box that is there keeps its tick. */
    fun list(text: String, selection: TextRange, kind: LineHead.Kind): Change {
        val lines = lines(text)
        val touched = touched(lines, selection)
        val meant = touched.filter { !lines[it].isBlank }.ifEmpty { listOf(touched.first) }
        val off = meant.all { lines[it].head.kind == kind }
        val changed = rewrite(text, lines, touched, selection) { line, column ->
            val sign = when { off -> ""; kind == LineHead.Kind.Number -> "1. "; line.head.inList && line.head.number == null -> line.head.sign; else -> "- " }
            LineHead(line.head.quote, "", sign, if (off || kind != LineHead.Kind.Check) "" else line.head.box.ifEmpty { "[ ] " }).let { if (off || !line.head.inList) it else it.indentedTo(column) }
        }
        if (!off) return changed
        // Without an empty line between them, a line below an item belongs to that item.
        val above = lines.getOrNull(meant.first() - 1)
        if (above == null || above.isBlank || !above.head.inList) return changed
        val new = changed.applyTo(text)
        val at = lines[meant.first()].start
        return Change.between(text, new.substring(0, at) + "\n" + new.substring(at), TextRange(changed.selection.start + 1, changed.selection.end + 1))
    }

    /** One step deeper; from the deepest place an item can have, back to the left. `null` when there is no item. */
    fun indent(text: String, selection: TextRange): Change? {
        val lines = lines(text)
        val touched = touched(lines, selection)
        val first = touched.map { lines[it] }.firstOrNull { !it.isBlank }?.takeIf { it.head.inList } ?: return null
        val above = lines.take(touched.first).lastOrNull { it.head.inList && it.head.column <= first.head.column }
        val target = if (above != null && above.head.column == first.head.column) above.head.inner else 0
        if (target == first.head.column) return null
        val by = target - first.head.column
        return rewrite(text, lines, touched, selection) { line, _ -> if (line.head.inList) line.head.indentedTo(line.head.column + by) else line.head }
    }

    /**
     * Gives the lines [touched] the head [head] makes of them (it gets the column their list puts them in) and moves what is indented
     * below them along, so that it stays below them. Numbers count on from the item above.
     */
    private fun rewrite(text: String, lines: List<Line>, touched: IntRange, selection: TextRange, head: (Line, Int) -> LineHead): Change {
        val out = lines.map { it.text }.toMutableList()
        val alone = touched.all { lines[it].isBlank }
        // of the items around a line: where they stood, and how far what is in them moves
        val around = ArrayDeque<Pair<Int, Int>>()
        for (i in touched.first..lines.lastIndex) {
            val line = lines[i]
            if (line.isBlank && !(alone && i == touched.first)) continue
            while (around.isNotEmpty() && around.last().first >= line.head.column) around.removeLast()
            if (i > touched.last && around.isEmpty()) break
            val column = line.head.column + (around.lastOrNull()?.second ?: 0)
            val new = if (i in touched) numbered(head(line, column), out, i) else line.head.indentedTo(column)
            around += line.head.column to new.inner - line.head.inner
            out[i] = new.toString() + line.content
        }
        fun moved(place: Int): Int {
            val at = lines.indexOfLast { it.start <= place }
            val start = (0 until at).sumOf { out[it].length + 1 }
            if (!selection.collapsed && place == lines[at].start) return start
            val behindHead = (place - lines[at].start - lines[at].head.length).coerceAtLeast(0)
            return start + out[at].length - lines[at].content.length + behindHead
        }
        return Change.between(text, out.joinToString("\n"), TextRange(moved(selection.start), moved(selection.end)))
    }

    private fun numbered(head: LineHead, lines: List<String>, at: Int): LineHead {
        if (head.number == null) return head
        val above = (at - 1 downTo 0).asSequence().map { lines[it] }.filter { it.isNotBlank() }.map(LineHead::of).takeWhile { it.column >= head.column }.firstOrNull { it.column == head.column }
        return head.copy(sign = "${(above?.number ?: 0) + 1}${head.sign.dropWhile(Char::isDigit)}")
    }

    /** Enter at [at]: the list or the quote goes on, or ends when nothing was written in it. `null`: just a line break. */
    fun enter(text: String, at: Int): Change? {
        val lines = lines(text)
        val index = lines.indexOfLast { it.start <= at }
        val line = lines[index]
        val head = line.head
        if (!head.inList && head.quote.isEmpty() || at < line.start + head.length || isCode(text, at)) return null
        if (line.content.isNotBlank()) {
            val new = head.next().toString()
            val changed = text.substring(0, at) + "\n" + new + text.substring(at).trimStart(' ')
            return Change.between(text, countedOn(changed, index + 1), TextRange(at + 1 + new.length))
        }
        val outer = lines.take(index).lastOrNull { it.head.inList && it.head.column < head.column }.takeIf { head.inList }
        // from a list in a list back to the outer one, from there to an empty line, which the end of a list needs
        val new = when { outer != null -> outer.head.next().copy(quote = head.quote).toString(); head.inList && head.quote.isNotEmpty() -> head.quote; index == 0 || lines[index - 1].isBlank -> ""; else -> "\n" }
        val end = line.start + line.text.length
        return Change(line.start, end, new, TextRange(line.start + new.length))
    }

    /** The numbers below the item in line [index] count on from it, as far as they counted before. */
    private fun countedOn(text: String, index: Int): String {
        val lines = text.split('\n').toMutableList()
        val head = LineHead.of(lines[index])
        var number = head.number ?: return text
        for (i in index + 1..lines.lastIndex) {
            if (lines[i].isBlank()) continue
            val below = LineHead.of(lines[i])
            if (below.column > head.column) continue
            if (below.column < head.column || below.number != number) break
            lines[i] = below.next().toString().dropLast(below.box.length) + below.box + lines[i].substring(below.length)
            number++
        }
        return lines.joinToString("\n")
    }

    /** Backspace at [at], right behind the sign of a line: the whole sign goes, a box is one thing to the person who sees it. */
    fun backspace(text: String, at: Int): Change? {
        val line = lines(text).last { it.start <= at }
        if (line.head.kind == null || at != line.start + line.head.length || isCode(text, at)) return null
        val start = line.start + line.head.quote.length
        return Change(start, at, "", TextRange(start))
    }

    private fun isCode(text: String, at: Int) = readMarkdown(text).marks.any { it.kind == Mark.Kind.CodeBlock && at in it.start..it.end }
}
