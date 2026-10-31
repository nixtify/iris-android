package org.stypox.dicio.iris.agent

/**
 * Turns a token stream into complete sentences so text-to-speech can start with the first
 * sentence while the model is still generating. Decimal numbers ("3.5") and common German
 * abbreviations ("z.B.", "Dr.") do not end a sentence.
 */
class SentenceSplitter {
    private val buffer = StringBuilder()

    /** Adds text and returns the sentences completed by it (possibly none). */
    fun push(chunk: String): List<String> {
        buffer.append(chunk)
        val out = ArrayList<String>()
        while (true) {
            val end = findBoundary(buffer) ?: break
            val sentence = buffer.substring(0, end).trim()
            buffer.delete(0, end)
            if (sentence.any { it.isLetterOrDigit() }) out.add(sentence)
        }
        return out
    }

    /** Returns the remaining unfinished text. */
    fun flush(): String? {
        val rest = buffer.toString().trim()
        buffer.setLength(0)
        return rest.takeIf { r -> r.any { it.isLetterOrDigit() } }
    }

    private fun findBoundary(s: CharSequence): Int? {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\n') return i + 1
            if (c == '.' || c == '!' || c == '?' || c == '…') {
                // need to see the next character to decide; wait for more input otherwise
                if (i + 1 >= s.length) return null
                var j = i + 1
                while (j < s.length && (s[j] == '.' || s[j] == '!' || s[j] == '?' || s[j] == '"' || s[j] == '“')) j++
                if (j >= s.length) return null
                if (!s[j].isWhitespace()) { i = j; continue }
                if (c == '.' && isAbbreviation(s, i)) { i = j; continue }
                return j
            }
            i++
        }
        return null
    }

    private fun isAbbreviation(s: CharSequence, dot: Int): Boolean {
        var start = dot
        while (start > 0 && !s[start - 1].isWhitespace()) start--
        val word = s.subSequence(start, dot + 1).toString().lowercase()
        // ordinal numbers like "3." and single letters like "z." in "z. B."
        if (word.length == 2 && (word[0].isDigit() || word[0].isLetter())) return true
        return word in ABBREVIATIONS || (word.count { it == '.' } >= 2)
    }

    private companion object {
        val ABBREVIATIONS = setOf("dr.", "prof.", "nr.", "ca.", "bzw.", "usw.", "etc.", "evtl.", "ggf.", "inkl.", "str.", "std.", "min.", "sek.", "uhr.")
    }
}
