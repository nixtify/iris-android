package app.iris.assistant

/**
 * The model is told to answer without Markdown; when one slips through, its marks are not shown or read out. Only unambiguous
 * marks go: bold and code markers, headings, links; a single "*" stays (it may be a multiplication).
 */
object SpokenMarkdown {
    private val link = Regex("\\[([^\\]]{1,200})]\\((https?://[^)\\s]{1,500})\\)")
    private val heading = Regex("(?m)^\\s{0,3}#{1,6}\\s+")
    private val bullet = Regex("(?m)^\\s{0,3}[-•]\\s+")

    fun plain(text: String): String = text
        .replace(link, "$1")
        .replace("**", "").replace("__", "").replace("`", "")
        .replace(heading, "")
        .replace(bullet, "• ")
        .trim()
}
