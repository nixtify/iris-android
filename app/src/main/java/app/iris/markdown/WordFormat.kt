package app.iris.markdown

import androidx.compose.ui.text.TextRange

/** Bold and italic: signs around words. The same button takes them away again. */
internal object WordFormat {
    fun bold(text: String, selection: TextRange) = toggle(text, selection, "**", Mark.Kind.Bold)
    fun italic(text: String, selection: TextRange) = toggle(text, selection, "*", Mark.Kind.Italic)

    /** From [start] to [end] with the signs at both ends, each [width] long. */
    private data class Span(val start: Int, val end: Int, val width: Int) {
        val inner get() = start + width..end - width
    }

    private fun spans(text: String, kind: Mark.Kind, width: Int) = readMarkdown(text).marks.filter { it.kind == kind }.map { Span(it.start, it.end, width) }

    fun isOn(marks: List<Mark>, selection: TextRange, kind: Mark.Kind): Boolean {
        val width = if (kind == Mark.Kind.Bold) 2 else 1
        return marks.any { it.kind == kind && if (selection.collapsed) selection.min in it.start + width..it.end - width else it.start <= selection.min && selection.max <= it.end }
    }

    private fun toggle(text: String, selection: TextRange, sign: String, kind: Mark.Kind): Change {
        val width = sign.length
        val spans = spans(text, kind, width)
        if (selection.collapsed) {
            val at = selection.min
            spans.firstOrNull { at in it.inner }?.let { span ->
                // at the end of bold words the person goes on in ordinary ones
                return if (at == span.end - width) Change(at, at, "", TextRange(span.end)) else without(text, listOf(span), selection)
            }
            if (signsBefore(text, at, sign) && signsBehind(text, at, sign)) return Change(at - width, at + width, "", TextRange(at - width))
            val word = wordAround(text, at) ?: return Change(at, at, sign + sign, TextRange(at + width))
            return with(text, listOf(word), spans, sign, selection)
        }
        val pieces = pieces(text, selection)
        if (pieces.isEmpty()) return Change(selection.min, selection.min, "", selection)
        val on = pieces.map { p -> p.withoutSigns(text).let { words -> spans.firstOrNull { it.start <= words.min && words.max <= it.end } } ?: typedAround(text, p, sign) }
        return if (on.all { it != null }) without(text, on.filterNotNull().distinct(), selection) else with(text, pieces.filterIndexed { i, _ -> on[i] == null }, spans, sign, selection)
    }

    /** `***so***` is bold, although a sign that only makes it italic may stand outside of the bold part. */
    private fun TextRange.withoutSigns(text: String): TextRange {
        val words = (min until max).filter { text[it] != '*' && text[it] != '_' }
        return if (words.isEmpty()) this else TextRange(words.first(), words.last() + 1)
    }

    /** The signs stand there, although they do not count at this place (`**"so"**a`): taken away, not doubled. */
    private fun typedAround(text: String, piece: TextRange, sign: String): Span? =
        if (signsBefore(text, piece.min, sign) && signsBehind(text, piece.max, sign)) Span(piece.min - sign.length, piece.max + sign.length, sign.length) else null

    private fun signsBefore(text: String, at: Int, sign: String) = text.substring(0, at).takeLastWhile { it == '*' }.length.let { if (sign.length == 2) it >= 2 else it % 2 == 1 }
    private fun signsBehind(text: String, at: Int, sign: String) = text.substring(at).takeWhile { it == '*' }.length.let { if (sign.length == 2) it >= 2 else it % 2 == 1 }

    private fun wordAround(text: String, at: Int): TextRange? {
        fun isLetter(i: Int) = text.getOrNull(i)?.let { it.isLetterOrDigit() || it.isSurrogate() } == true
        if (!isLetter(at - 1) || !isLetter(at)) return null
        var start = at
        var end = at
        while (isLetter(start - 1)) start--
        while (isLetter(end)) end++
        return TextRange(start, end)
    }

    /** The words of each selected line, without the signs before them and the spaces around them: signs do not reach over blocks. */
    private fun pieces(text: String, selection: TextRange): List<TextRange> = buildList {
        var lineStart = 0
        for (line in text.split('\n')) {
            var start = maxOf(selection.min, lineStart + LineHead.of(line).length)
            var end = minOf(selection.max, lineStart + line.length)
            while (start < end && text[start].isWhitespace()) start++
            while (end > start && text[end - 1].isWhitespace()) end--
            if (start < end) add(TextRange(start, end))
            lineStart += line.length + 1
        }
    }

    private fun without(text: String, spans: List<Span>, selection: TextRange) =
        edited(text, selection, spans.flatMap { listOf(Edit(it.start, it.width, ""), Edit(it.end - it.width, it.width, "")) })

    private fun with(text: String, pieces: List<TextRange>, spans: List<Span>, sign: String, selection: TextRange): Change {
        // Bold words among or next to them become part of the whole. Pieces that such words join are one, and so are those joined by
        // italic words: signs that cross each other would not count.
        val across = readMarkdown(text).marks.filter { it.kind == Mark.Kind.Bold || it.kind == Mark.Kind.Italic }
        val wholes = mutableListOf<TextRange>()
        for (piece in pieces) {
            val within = spans.filter { it.start <= piece.max && it.end >= piece.min }
            val start = minOf(piece.min, within.minOfOrNull { it.start } ?: piece.min)
            val end = maxOf(piece.max, within.maxOfOrNull { it.end } ?: piece.max)
            val last = wholes.lastOrNull()
            if (last != null && (start <= last.max || across.any { it.start < last.max && it.end > start })) wholes[wholes.lastIndex] = TextRange(minOf(start, last.min), maxOf(end, last.max))
            else wholes += TextRange(start, end)
        }
        val inside = spans.filter { span -> wholes.any { it.min <= span.start && span.end <= it.max } }
        return edited(text, selection, wholes.flatMap { listOf(Edit(it.min, 0, sign), Edit(it.max, 0, sign)) } + inside.flatMap { listOf(Edit(it.start, it.width, ""), Edit(it.end - it.width, it.width, "")) })
    }

    private data class Edit(val at: Int, val length: Int, val new: String)

    private fun edited(text: String, selection: TextRange, edits: List<Edit>): Change {
        var new = text
        // at the same place the old sign goes before the new one comes
        edits.sortedWith(compareByDescending<Edit> { it.at }.thenByDescending { it.length }).forEach { new = new.replaceRange(it.at, it.at + it.length, it.new) }
        // what was selected stays selected, the signs around it are not part of it
        fun moved(place: Int, opening: Boolean) = place + edits.sumOf { e ->
            when {
                e.at + e.length <= place && (e.at < place || opening || e.length > 0) -> e.new.length - e.length
                e.at < place -> e.at - place
                else -> 0
            }
        }
        val start = moved(selection.min, opening = true)
        return Change.between(text, new, TextRange(start, if (selection.collapsed) start else maxOf(start, moved(selection.max, opening = false))))
    }
}
