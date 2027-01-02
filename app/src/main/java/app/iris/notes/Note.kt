package app.iris.notes

import java.time.Instant

/** A note with its whole text, Markdown as it is stored. */
data class Note(
    val id: String, val title: String, val text: String, val created: Instant, val modified: Instant,
    val pinned: Boolean = false, val tags: List<String> = emptyList(),
) {
    /** The title was made of the first line of the text, as with a note that was only spoken, and says nothing that is not there. */
    val untitled: Boolean get() = firstLine(text).let { it == title || it.length > TITLE_CUT && title.length >= TITLE_CUT / 2 && it.startsWith(title) }

    /** What stands for the note in a list. A title that was cut goes on. */
    val heading: String get() = if (untitled) firstLine(text) else title
    /** The text below [heading]. */
    val rest: String get() = (if (untitled) text.trimStart().substringAfter('\n', "") else text).trim()

    companion object {
        /** A title that is made of a text is at most this long, as in the core (`iris-store`, notes/import.rs). */
        private const val TITLE_CUT = 60
        private val ReversesText = Regex("[\u202A-\u202E\u2066-\u2069]")
        private val Unusable = Regex("[\\p{Cc}\\s]+")

        private fun firstLine(text: String): String = text.trimStart().substringBefore('\n').trimEnd()

        /** The title of a text that has none: its first line, ending after a whole word where it is too long. Empty when the text is. */
        fun titleOf(text: String): String {
            val line = firstLine(text).replace(ReversesText, "").replace(Unusable, " ").trim()
            if (line.codePointCount(0, line.length) <= TITLE_CUT) return line
            val cut = line.substring(0, line.offsetByCodePoints(0, TITLE_CUT))
            val word = if (line[cut.length] == ' ') cut.length else cut.lastIndexOf(' ')
            return if (word * 2 >= cut.length) cut.substring(0, word).trimEnd() else cut
        }
    }
}

/** What the store says to a change. */
sealed interface Answer {
    /** It is stored as [step], which can be taken back as a whole. Null when nothing was different. [made] are the ids of what is new. */
    data class Done(val step: String?, val made: List<String> = emptyList()) : Answer
    data class Refused(val why: Refusal) : Answer
    /** The same was changed elsewhere since it was read, and is [now] this. Nothing was changed. */
    data class Changed(val now: Note) : Answer
}

/** What becomes of a note that was changed elsewhere while its page was open. */
enum class Clash {
    /** Nothing yet, see [Answer.Changed]. */
    Ask,
    /** What was written takes its place. */
    Replace,
    /** What was written becomes a note of its own next to it. */
    KeepBoth,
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
