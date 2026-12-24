package app.iris.markdown

import androidx.compose.ui.text.TextRange

object Checks {
    /** Lists and quotes may stand in each other, in any order. */
    private val Box = Regex("""^(?:[ \t]*(?:>|(?:[-*+]|\d{1,9}[.)])(?=[ \t])))*[ \t]*(?:[-*+]|\d{1,9}[.)])[ \t]+\[([ xX])]""")

    /**
     * Ticks the box in line [line] of [text], or takes the tick away: one character changes. [content] is the line the person saw. `null`
     * when it is another one by now, so that nothing else is ticked in its place.
     */
    fun toggle(text: String, line: Int, content: String): Change? {
        var start = 0
        repeat(line) { start = text.nextLine(start) ?: return null }
        if (text.lineAt(start) != content) return null
        val sign = Box.find(content)?.groups?.get(1) ?: return null
        val at = start + sign.range.first
        return Change(at, at + 1, if (sign.value == " ") "x" else " ", TextRange(at + 1))
    }

    /** Where the line after the one at [start] begins. A lone \r ends a line too, as it does for the reader. */
    private fun String.nextLine(start: Int): Int? {
        val end = indexOfAny(charArrayOf('\n', '\r'), start)
        return when { end < 0 -> null; startsWith("\r\n", end) -> end + 2; else -> end + 1 }
    }
}
