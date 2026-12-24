package app.iris.ui.topics

import app.iris.ui.list.Piece
import java.text.Normalizer
import java.util.Locale

/** Looks for words in titles: all of them have to be there, large or small and with or without accents, also in the middle of a word. */
internal class TitleSearch(query: String) {
    private val words = query.trim().split(Whitespace).map(::plain).filter { it.isNotEmpty() }

    /** [title] with what was found marked, or null when it does not fit. */
    fun find(title: String): List<Piece>? {
        if (words.isEmpty()) return null
        // one place in the plain text for every place in the title, however many characters it takes there
        val from = ArrayList<Int>()
        val text = StringBuilder()
        title.forEachIndexed { i, c -> plain(c.toString()).forEach { text.append(it); from += i } }
        val hit = BooleanArray(title.length)
        for (word in words) {
            var at = text.indexOf(word)
            if (at < 0) return null
            while (at >= 0) {
                for (i in from[at]..from[at + word.length - 1]) hit[i] = true
                at = text.indexOf(word, at + word.length)
            }
        }
        // an accent of its own belongs to its letter
        for (i in 1 until title.length) if (plain(title[i].toString()).isEmpty()) hit[i] = hit[i - 1]
        val pieces = mutableListOf<Piece>()
        var start = 0
        for (i in 1..title.length) if (i == title.length || hit[i] != hit[start]) { pieces += Piece(title.substring(start, i), hit[start]); start = i }
        return pieces
    }

    private fun plain(text: String) = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Marks, "").replace("ß", "ss")

    private companion object {
        val Whitespace = Regex("\\s+")
        val Marks = Regex("\\p{Mn}+")
    }
}
