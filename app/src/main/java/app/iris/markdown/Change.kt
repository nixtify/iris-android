package app.iris.markdown

import androidx.compose.ui.text.TextRange

/** [text] takes the place of what stands from [start] to [end]; then [selection] is chosen. */
data class Change(val start: Int, val end: Int, val text: String, val selection: TextRange) {
    fun applyTo(whole: String) = whole.replaceRange(start, end, text)

    companion object {
        /** The smallest change that makes [new] of [old]. */
        fun between(old: String, new: String, selection: TextRange): Change {
            val before = old.commonPrefixWith(new).length
            val after = old.substring(before).commonSuffixWith(new.substring(before)).length
            return Change(before, old.length - after, new.substring(before, new.length - after), selection)
        }
    }
}
