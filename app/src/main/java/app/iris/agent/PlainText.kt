package app.iris.agent

/**
 * The model is told to answer without Markdown. When some slips through, its marks are neither shown nor read out. Only unambiguous
 * marks go (bold, code, headings, links); a single "*" stays, it may be a multiplication.
 */
internal object PlainText {
    private val link = Regex("\\[([^\\]]{1,200})]\\((https?://[^)\\s]{1,500})\\)")
    private val heading = Regex("(?m)^[ \\t]{0,3}#{1,6}[ \\t]+")
    private val bullet = Regex("(?m)^([ \\t]{0,6})[-*+][ \\t]+")
    private val bold = Regex("(\\*\\*|__)(?=\\S)(.+?)(?<=\\S)\\1")
    private val fence = Regex("(?m)^```.*\\n?")

    fun of(markdown: String): String = markdown
        .replace(fence, "").replace(link, "$1").replace(heading, "").replace(bullet, "$1• ").replace(bold, "$2").replace("`", "")
        .trim()

    private val openLink = Regex("\\[([^\\]\\n]{0,200})(?:](?:\\([^)\\s]{0,500})?)?$")
    private val markAtTheEnd = Regex("(?:^[ \\t]{0,6}(?:[-+]|#{1,6})[ \\t]*|[*_`]+)$")
    private val pair = Regex("\\*\\*|__")

    /**
     * [of] for text that is still being written: a mark whose other half has not come yet is left out as well, so that nothing shows up
     * only to vanish with the next piece.
     */
    fun soFar(markdown: String): String {
        val lastLine = markdown.lastIndexOf('\n') + 1
        var open = markdown.substring(lastLine).replace(openLink, "$1").replace(markAtTheEnd, "")
        for (mark in listOf("**", "__")) {
            val at = pair.findAll(open).filter { it.value == mark }.toList()
            if (at.size % 2 == 1 && !open[at.last().range.last + 1].isWhitespace()) open = open.removeRange(at.last().range)
        }
        return of(markdown.substring(0, lastLine) + open)
    }
}
