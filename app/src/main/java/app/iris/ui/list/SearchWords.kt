package app.iris.ui.list

/**
 * What the length of the words says about a search. The core looks for words of one or two characters in titles only, each word by
 * itself (`iris-store`, `search.rs`), so the person is told when there are any.
 */
internal data class SearchWords(val short: Boolean, val long: Boolean) {
    companion object {
        private val Hidden = "\u00AD\u200B\u200C\u200D\u200E\u200F\u2060\uFEFF".toSet()

        fun of(query: String): SearchWords {
            // "ß" is also looked for as "ss", which can make three characters of two
            val lengths = query.split { it.isWhitespace() || it.isISOControl() }
                .map { word -> word.filter { it !in Hidden }.lowercase().replace("ß", "ss").let { it.codePointCount(0, it.length) } }.filter { it > 0 }
            return SearchWords(lengths.any { it < 3 }, lengths.any { it >= 3 })
        }

        private fun String.split(at: (Char) -> Boolean): List<String> = fold(mutableListOf(StringBuilder())) { words, c ->
            if (at(c)) words += StringBuilder() else words.last().append(c)
            words
        }.map { it.toString() }
    }
}
