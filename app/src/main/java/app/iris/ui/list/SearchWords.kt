package app.iris.ui.list

/**
 * What the length of the words says about a search. Beside a longer word, the core looks for one of one or two characters in texts too;
 * by itself only in titles (`iris-store`, `search.rs`), and the person is told so.
 */
internal object SearchWords {
    private val Hidden = "\u00AD\u200B\u200C\u200D\u200E\u200F\u2060\uFEFF".toSet()
    private val Gaps = Regex("[\\s\\p{Cc}\\p{Z}]+")

    fun areAllShort(query: String): Boolean {
        // "ß" is also looked for as "ss", which can make three characters of two
        val lengths = query.split(Gaps).map { word -> word.filter { it !in Hidden }.lowercase().replace("ß", "ss").let { it.codePointCount(0, it.length) } }.filter { it > 0 }
        return lengths.isNotEmpty() && lengths.all { it < 3 }
    }
}
