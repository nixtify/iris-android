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
}
