package app.iris.markdown

/** What stands before the words of a line: the signs of quotes, the indentation, and the sign of a heading or of a list item. */
internal data class LineHead(val quote: String, val indent: String, val sign: String, val box: String) {
    enum class Kind { Heading, Check, Bullet, Number }

    val length get() = quote.length + indent.length + sign.length + box.length
    val kind: Kind? get() = when {
        sign.isEmpty() -> null
        sign[0] == '#' -> Kind.Heading
        box.isNotEmpty() -> Kind.Check
        sign[0].isDigit() -> Kind.Number
        else -> Kind.Bullet
    }
    val inList get() = kind != null && kind != Kind.Heading
    /** 1 to 6 for a heading, otherwise 0. */
    val level get() = if (kind == Kind.Heading) sign.count { it == '#' } else 0
    val number: Long? get() = if (sign.firstOrNull()?.isDigit() == true) sign.takeWhile { it.isDigit() }.toLong() else null
    /** How far the line is indented, and where what belongs to its item begins. */
    val column get() = indent.sumOf { (if (it == '\t') 4 else 1).toInt() }
    val inner get() = column + if (inList) sign.length else 0

    /** The head of the item that follows this one. */
    fun next(): LineHead = copy(sign = number?.let { "${it + 1}${sign.dropWhile(Char::isDigit)}" } ?: sign, box = if (box.isEmpty()) "" else "[ ] ")
    fun indentedTo(column: Int) = if (column == this.column) this else copy(indent = " ".repeat(column.coerceAtLeast(0)))
    override fun toString() = quote + indent + sign + box

    companion object {
        private val Form = Regex("""((?:[ \t]{0,3}>[ \t]?)*)([ \t]*)(?:(#{1,6}[ \t]+)|((?:[-*+]|\d{1,9}[.)])[ \t]+)(\[[ xX]](?:[ \t]+|$))?)?""")

        fun of(line: String): LineHead {
            val (quote, indent, heading, item, box) = Form.matchAt(line, 0)!!.destructured
            return LineHead(quote, indent, heading + item, box)
        }
    }
}
