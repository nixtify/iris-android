package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.Normalizer

/** Reads which school subject a sentence names, among the subjects that exist right now ("Mathe" -> Mathematik, "maths" -> Mathematics). Value reading only. */
object SubjectMatch {
    /** A confession, as timetables shorten it ([short]) and as its written-out words begin. "Ev. Religion" and "Kath. Religion" are two subjects. */
    private class Confession(val short: Set<String>, val beginnings: List<String>) {
        fun isNamedBy(word: String) = word in short || beginnings.any(word::startsWith)
    }

    private val CONFESSIONS = listOf(
        Confession(setOf("ev", "evang"), listOf("evangel", "protestant")),
        Confession(setOf("rk", "kath"), listOf("kathol", "cathol")),
        Confession(setOf("orth"), listOf("orthodox")),
        Confession(setOf("isl"), listOf("islam")),
        Confession(setOf("jüd"), listOf("jüdisch", "jewish")),
    )

    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

    private fun words(s: String) = Normalizer.normalize(s).split(SEPARATORS).filter { it.isNotEmpty() }
    private fun confession(word: String) = CONFESSIONS.firstOrNull { it.isNamedBy(word) }

    /** Whether the word [said] stands for [word] of a subject: their first four letters are the same, or its three begin it. */
    private fun isSaid(word: String, said: String) =
        (said.length >= 4 && word.length >= 4 && said.take(4) == word.take(4)) || (said.length == 3 && word.startsWith(said))

    /**
     * How many words of [subject] the sentence [said] names; 0 when it is about something else. The word that says what is taught has to be among them, or the
     * confession, written out so far that it cannot be another word ("ev." is also "eventuell"). Who names a confession does not mean the subject of another one.
     */
    private fun fit(subject: String, said: List<String>): Int {
        val words = words(subject)
        val own = words.firstNotNullOfOrNull(::confession)
        val asked = said.mapNotNull(::confession)
        if (own != null && asked.isNotEmpty() && own !in asked) return 0
        val taught = words.firstOrNull { it.length >= 3 && confession(it) == null } ?: words.firstOrNull { it.length >= 3 } ?: return 0
        val named = said.any { isSaid(taught, it) } || own != null && said.any { it.length >= 4 && confession(it) == own }
        if (!named) return 0
        return words.count { word -> said.any { isSaid(word, it) || word == it } || confession(word)?.let { it in asked } == true }.coerceAtLeast(1)
    }

    /** The subject (as spelled in [subjects]) that [text] names; of several the one it names with the most words, and then the first. */
    fun find(text: String, subjects: Collection<String>): String? {
        val said = words(text)
        return subjects.maxByOrNull { fit(it, said) }?.takeIf { fit(it, said) > 0 }
    }

    fun matches(subject: String, hint: String): Boolean = fit(subject, words(hint)) > 0 || Normalizer.normalize(hint) == Normalizer.normalize(subject)
}
