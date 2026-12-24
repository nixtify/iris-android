package app.iris.markdown

import androidx.compose.runtime.Immutable

/**
 * A Markdown text as it was read ([readMarkdown]): [rows] for showing it, [marks] for showing it while it is written. Both only
 * point into [text]; nothing is ever written back from them, so what a reader does not understand stays as it was typed.
 */
@Immutable
class Markdown internal constructor(val text: String, val rows: List<Row>, val marks: List<Mark>)

/** One block as it is shown, from [start] to [end] in the text. */
@Immutable
data class Row(
    val start: Int,
    val end: Int,
    val body: Body,
    /** How many lists it is in. */
    val indent: Int = 0,
    /** How many quotes it is in. */
    val quotes: Int = 0,
    /** Stands before the first block of a list item. */
    val marker: Marker? = null,
    /** It is the rest of the block before it: long ones are shown in several pieces ([inPieces]). */
    val continues: Boolean = false,
)

@Immutable
sealed interface Body {
    /** [heading]: 1 to 6, or 0 for ordinary text. */
    data class Words(val shown: Shown, val heading: Int = 0) : Body
    data class Code(val shown: Shown) : Body
    /** What is shown just as it was typed: a table, HTML, the address of a link that is named elsewhere. */
    data class Typed(val shown: Shown) : Body
    data object Line : Body
}

@Immutable
sealed interface Marker {
    data object Bullet : Marker
    data class Number(val text: String) : Marker
    /** [line] counts from 0; [content] is the whole line, to notice when it is another one by now ([Checks.toggle]). */
    data class Check(val done: Boolean, val line: Int, val content: String) : Marker
}

/** [text] is what a person reads, without the signs of Markdown. */
@Immutable
class Shown internal constructor(val text: String, val looks: List<Stretch>, private val places: IntArray, private val end: Int) {
    /** Where the character at [at] stands in the note; behind the last one, where the block ends. */
    fun placeOf(at: Int): Int = places.getOrElse(at) { end }

    /** This text in pieces of whole lines, about [length] characters each. */
    internal fun pieces(length: Int): List<Shown> {
        var from = 0
        return buildList {
            while (from < text.length) {
                val to = if (text.length - from <= length) text.length else text.indexOf('\n', from + length).let { if (it < 0) text.length else it }
                val within = looks.filter { it.start < to && it.end > from }.map { it.copy(start = maxOf(it.start, from) - from, end = minOf(it.end, to) - from) }
                add(Shown(text.substring(from, to), within, places.copyOfRange(from, to), placeOf(to)))
                from = to + 1
            }
        }
    }

    override fun equals(other: Any?) = other is Shown && text == other.text && looks == other.looks && end == other.end && places.contentEquals(other.places)
    override fun hashCode() = text.hashCode()
    override fun toString() = "Shown($text, $looks)"
}

@Immutable
data class Stretch(val start: Int, val end: Int, val look: Look)

@Immutable
sealed interface Look {
    data object Bold : Look
    data object Italic : Look
    data object Struck : Look
    data object Code : Look
    data class Link(val target: String) : Look
}

/** What the stretch from [start] to [end] of the typed text is. */
@Immutable
data class Mark(val start: Int, val end: Int, val kind: Kind) {
    sealed interface Kind {
        /** A character that only says how other text looks: `**`, `#`, `- `. */
        data object Sign : Kind
        data object Number : Kind
        data object Bold : Kind
        data object Italic : Kind
        data object Struck : Kind
        data object Code : Kind
        data object CodeBlock : Kind
        data object Link : Kind
        data object Quote : Kind
        data class Heading(val level: Int) : Kind
        /** `- [ ]`, over which a box is drawn. */
        data class Box(val done: Boolean) : Kind
        /** The text behind a box that is ticked. */
        data object Done : Kind
    }
}
