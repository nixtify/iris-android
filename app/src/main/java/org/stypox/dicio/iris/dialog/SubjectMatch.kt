package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.Normalizer

/** Reads which school subject a sentence names, among the subjects that exist right now ("Mathe" -> Mathematik, "maths" -> Mathematics). Value reading only. */
object SubjectMatch {
    private fun words(s: String) = Normalizer.normalize(s).split(' ').filter { it.length >= 3 }

    /** The subject (as spelled in [subjects]) whose first four letters start one of the sentence's words, or the other way round. */
    fun find(text: String, subjects: Collection<String>): String? {
        val ws = words(text)
        return subjects.firstOrNull { subj ->
            val sw = words(subj).firstOrNull() ?: return@firstOrNull false
            ws.any { w -> (w.length >= 4 && sw.length >= 4 && w.take(4) == sw.take(4)) || (w.length == 3 && sw.startsWith(w)) }
        }
    }

    fun matches(subject: String, hint: String): Boolean = find(hint, listOf(subject)) != null || Normalizer.normalize(hint) == Normalizer.normalize(subject)
}
