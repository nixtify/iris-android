package app.iris.assistant

import app.iris.agent.PlainText

/** One sentence to be read. [until] is the plain text of the answer up to its end, which is what the chat shows of it. */
data class Sentence(val text: String, val until: String, /** An item of a numbered list: its number is counted off. */ val listed: Boolean = false)

/**
 * Takes the sentences out of a text while it is still being written. A sentence is given out once, and only when it stands: when the text
 * goes on behind it or is complete. Where that is not certain (an abbreviation, a number, an open Markdown mark) it waits for the next end.
 * How the text arrives makes no difference: letter by letter gives the same sentences as all at once.
 */
class Sentences(private val abbreviations: Set<String>) {
    /** The Markdown up to the end of the last sentence given out. */
    private var taken = ""
    /** The sentences of this text so far, and those of the texts it replaced. */
    private val current = mutableListOf<String>()
    private val earlier = mutableListOf<List<String>>()
    /** What came before and this text repeats so far, from its first sentence on: that is not given out again. */
    private var repeated = emptyList<List<String>>()
    /** Inside a numbered list, whose last item may end without a line break. */
    private var counting = false

    /** The sentences that stand now and did not before. [markdown] is the whole text so far; [complete] when nothing will follow. */
    fun next(markdown: String, complete: Boolean = false): List<Sentence> {
        if (!markdown.startsWith(taken)) startOver()
        val new = mutableListOf<Sentence>()
        while (true) {
            val end = end(markdown, taken.length, complete) ?: break
            val sentence = sentence(markdown, end)
            taken = markdown.substring(0, end)
            if (sentence.text.none { it.isLetterOrDigit() }) continue
            repeated = repeated.filter { it.getOrNull(current.size) == sentence.text }
            current += sentence.text
            if (repeated.isEmpty()) new += sentence
        }
        return new
    }

    /**
     * What comes next is another text. As far as it begins with the same sentences as the ones before it, those are not given out again;
     * from the first other sentence on all are, also one that was there somewhere before. The last [unsaid] sentences given out were
     * dropped, so they count as new.
     */
    fun startOver(unsaid: Int = 0) {
        earlier += current.dropLast(unsaid)
        // it may repeat the last text or go back to an earlier one
        repeated = earlier.indices.map { earlier.drop(it).flatten() }.filter { it.isNotEmpty() }
        taken = ""; counting = false; current.clear()
    }

    private fun sentence(markdown: String, end: Int): Sentence {
        val until = PlainText.of(markdown.substring(0, end))
        val before = PlainText.of(taken)
        val text = (if (until.startsWith(before)) until.substring(before.length) else PlainText.of(markdown.substring(taken.length, end))).trim()
        val number = if (taken.isEmpty() || taken.endsWith("\n")) numbered.find(text)?.groupValues?.get(1) else null
        // The first one is only counted off when something follows: a lone "1. Hilfe" is no list.
        val item = number != null && (counting || number == "1" && end < markdown.length || markdown[end - 1] == '\n')
        counting = counting || item
        return Sentence(text, until, listed = item)
    }

    /** Where the sentence that begins at [from] ends (exclusive), or null as long as that is open. */
    private fun end(text: String, from: Int, complete: Boolean): Int? {
        val marks = OpenMarks()
        var comma = -1
        var i = from
        while (i < text.length) {
            val c = text[i]
            if (c == '\n') return i + 1
            if (i - from >= LONG && comma > 0) return comma + 1
            marks.read(text, i)
            if (c in ENDS || c in PAUSES) {
                // The end is certain when a space and then something else follow.
                var next = i + 1
                if (c in ENDS) while (next < text.length && (text[next] in ENDS || text[next] in CLOSING)) next++
                val space = next
                while (next < text.length && text[next].isWhitespace() && text[next] != '\n') next++
                if (next == text.length) return if (complete) text.length else null
                if (next > space && text[next] != '\n') when {
                    c in PAUSES -> if (!marks.open) comma = i
                    c != '.' || endsHere(text, from, i) -> if (!marksOpenAfter(marks, text, i + 1, space)) return space
                }
            }
            i++
        }
        return if (complete && from < text.length) text.length else null
    }

    private fun marksOpenAfter(marks: OpenMarks, text: String, from: Int, to: Int): Boolean {
        val after = marks.copy()
        for (i in from until to) after.read(text, i)
        return after.open
    }

    /** Whether the full stop at [dot] ends a sentence and not just "Dr.", "z. B.", "22." or "2.0". */
    private fun endsHere(text: String, from: Int, dot: Int): Boolean {
        var start = dot
        while (start > from && text[start - 1].isLetterOrDigit()) start--
        val word = text.substring(start, dot)
        return !(word.length == 1 || word.isNotEmpty() && word.all { it.isDigit() } || word in abbreviations)
    }

    /** Which Markdown marks are open at a place in a line. Only what came before counts, so that the answer never changes later. */
    private data class OpenMarks(var bold: Boolean = false, var underlined: Boolean = false, var code: Boolean = false, var link: Link = Link.NONE) {
        enum class Link { NONE, TEXT, CLOSED, ADDRESS }

        val open: Boolean get() = bold || underlined || code || link == Link.TEXT || link == Link.ADDRESS

        fun read(text: String, i: Int) {
            val c = text[i]
            // a pair counts at its second character
            if (i > 0 && text[i - 1] == c && !(i > 1 && text[i - 2] == c)) { if (c == '*') bold = !bold; if (c == '_') underlined = !underlined }
            if (c == '`') code = !code
            link = when {
                c == '[' -> Link.TEXT
                link == Link.TEXT -> if (c == ']') Link.CLOSED else Link.TEXT
                link == Link.CLOSED -> if (c == '(') Link.ADDRESS else Link.NONE
                link == Link.ADDRESS -> if (c == ')' || c.isWhitespace()) Link.NONE else Link.ADDRESS
                else -> Link.NONE
            }
        }
    }

    companion object {
        /** From this length on a comma is a good enough place to breathe. */
        const val LONG = 200
        private const val ENDS = ".!?:…"
        private const val PAUSES = ",;"
        private const val CLOSING = "\"'“”‘’»«)]*_`"
        private val numbered = Regex("^(\\d{1,2})\\. ")
        /** The languages with a list of abbreviations in `assets/speech`. */
        private val languages = listOf("de", "en")

        /** The abbreviations of all languages: the model answers in the user's language, whatever the phone is set to. */
        fun abbreviations(open: (String) -> java.io.InputStream): Set<String> = languages.flatMapTo(HashSet()) { language ->
            open("speech/abbreviations-$language.txt").bufferedReader().useLines { lines -> lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList() }
        }
    }
}
