package app.iris.notes

import app.iris.markdown.Body
import app.iris.markdown.Marker
import app.iris.markdown.readMarkdown
import java.time.Instant

/** A note with its whole text, Markdown as it is stored. */
data class Note(
    val id: String, val title: String, val text: String, val created: Instant, val modified: Instant,
    val pinned: Boolean = false, val tags: List<String> = emptyList(),
    /** The folder it lies in, null at the top level, and the names that lead there. */
    val folder: String? = null, val path: List<String> = emptyList(),
) {
    /** The title was made of the first line of the text, as with a note that was only spoken, and says nothing that is not there. */
    val untitled: Boolean get() = title == titleOf(text) || firstLine(text).let { it == title || it.length > SPOKEN_CUT && title.length >= SPOKEN_CUT / 2 && it.startsWith(title) }
    /** What the person called it, empty when nobody did. */
    val ownTitle: String get() = if (untitled) "" else title

    /** What stands for the note in a list. A title that was cut goes on. */
    val heading: String get() = if (untitled) firstWords(text) else title
    /** The text below [heading]. */
    val rest: String get() = (if (untitled) text.trimStart().substringAfter('\n', "") else text).trim()

    companion object {
        /** The longest title there can be (`iris-store`, notes/note.rs). */
        const val TITLE_MAX = 200
        /** The core cuts the title of a text that came without one here (`iris-store`, notes/import.rs). */
        private const val SPOKEN_CUT = 60
        /** As much of a text as is read for its first line. */
        private const val START = 2_000
        private val ReversesText = Regex("[\u202A-\u202E\u2066-\u2069]")
        private val Unusable = Regex("[\\p{Cc}\\s]+")

        private fun firstLine(text: String): String = text.trimStart().substringBefore('\n').trimEnd()

        /** The first line without the signs of Markdown. Where there are only signs, such as a rule, they are all there is to say. */
        private fun firstWords(text: String): String {
            val rows = readMarkdown(text.trimStart().take(START)).rows
            val words = rows.withIndex().firstNotNullOfOrNull { (at, row) ->
                // "24. Dezember" is no list: like the core, only what begins at 1 and goes on is one
                val number = (row.marker as? Marker.Number)?.text?.takeIf { it.dropLast(1).toIntOrNull().let { n -> n == null || n > 1 } || rows.getOrNull(at + 1)?.marker !is Marker.Number }
                when (val body = row.body) { is Body.Words -> body.shown; is Body.Code -> body.shown; is Body.Typed -> body.shown; Body.Line -> null }?.text?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }?.let { if (number == null) it else "$number $it" }
            }
            return words ?: firstLine(text)
        }

        /** [title] as a title can be: on one line, and without what turns the text after it around. */
        fun usable(title: String): String = title.replace(ReversesText, "").replace(Unusable, " ").trim()

        /** The title of a text that has none: its first line, ending after a whole word where it is too long. Empty when the text is. */
        fun titleOf(text: String): String {
            val line = usable(firstWords(text))
            if (line.codePointCount(0, line.length) <= TITLE_MAX) return line
            val cut = line.substring(0, line.offsetByCodePoints(0, TITLE_MAX))
            val word = if (line[cut.length] == ' ') cut.length else cut.lastIndexOf(' ')
            return if (word * 2 >= cut.length) cut.substring(0, word).trimEnd() else cut
        }
    }
}

/** What the store says to a change. */
sealed interface Answer {
    /** It is stored as [step], which can be taken back as a whole. Null when nothing was different. */
    data class Done(val step: String?) : Answer
    data class Refused(val why: Refusal) : Answer
}

/** What the store says to what was written on the page of a note. */
sealed interface Written {
    /** The store has [note] now. [step] is still open: what is written next goes on with it, until it is ended. */
    data class Done(val note: Note, val step: String) : Written
    data class Refused(val why: Refusal) : Written
}

/** Why a change was refused. Nothing was changed then. */
sealed interface Refusal {
    /** Another folder in the same place is called [name]. */
    data class NameTaken(val name: String) : Refusal
    /** The name of a folder or a tag. */
    data class NameTooLong(val name: String, val max: Int) : Refusal
    /** It has characters in it that no name may have, or none that can be seen. */
    data class NameUnusable(val name: String) : Refusal
    data object TitleTooLong : Refusal
    /** It has characters in it that no title may have, or none that can be seen. */
    data object TitleUnusable : Refusal
    /** A folder would lie in itself. */
    data object InItself : Refusal
    /** What was to be changed is not there any more. */
    data object Gone : Refusal
}

/** What came of taking a step back. */
sealed interface Undone {
    /** [step] is the undo itself: taken back, the change is there again. [lost] are the tags that are gone since and did not come back. */
    data class Back(val step: String, val lost: List<String>) : Undone
    /** It was changed again since, or is gone, and stays as it is. */
    data object Late : Undone
}

/** The store could not do it: [code] is its own word for that. */
class NotesFailed(val code: String) : RuntimeException(code)
