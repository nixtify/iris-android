package app.iris.skills

import java.text.Normalizer
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.nluRegex

/** Forgiving title matching for speech-recognition output ("attack on diamond" for "Attack on Titan"). */
object FuzzyTitle {
    private fun norm(s: String): List<String> = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9 ]"), " ").split(' ').filter { it.isNotBlank() }

    private fun lev(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    private fun sim(a: String, b: String): Double = if (a.isEmpty() && b.isEmpty()) 1.0 else 1.0 - lev(a, b).toDouble() / max(a.length, b.length)

    /** 0..1: how well [query] matches [title]. */
    fun score(query: String, title: String): Double {
        val q = norm(query); val t = norm(title)
        if (q.isEmpty() || t.isEmpty()) return 0.0
        val whole = sim(q.joinToString(" "), t.joinToString(" "))
        // Each spoken word to its closest word of the title; the title's own words count too, so a one-word guess of a
        // long title does not win.
        val forward = q.map { w -> t.maxOf { sim(w, it) } }.average()
        val backward = t.map { w -> q.maxOf { sim(w, it) } }.average()
        return 0.4 * whole + 0.35 * forward + 0.25 * backward
    }

    /** The best-matching title above a forgiving threshold, or null. */
    fun best(query: String, titles: List<String>, threshold: Double = 0.6): String? =
        titles.map { it to score(query, it) }.maxByOrNull { it.second }?.takeIf { it.second >= threshold }?.first

    /**
     * Titles (or names) that match [query] about as well as the best one, best first, at most [limit]. A name that contains
     * every spoken word ("Anna" for "Anna Müller") counts as a very good match.
     */
    fun rank(query: String, titles: List<String>, limit: Int = 3, threshold: Double = 0.6): List<String> {
        val q = norm(query)
        if (q.isEmpty()) return emptyList()
        val scored = titles.map { title ->
            val words = norm(title)
            val contains = q.all { w -> words.any { it == w || (w.length >= 3 && it.startsWith(w)) } }
            // One spoken word that sounds like one word of the name ("untest" for "Untis Mobile").
            val near = if (q.size == 1 && q[0].length >= 4) words.filter { it.length >= 4 }.maxOfOrNull { sim(q[0], it) } ?: 0.0 else 0.0
            title to (if (contains) maxOf(0.9, score(query, title)) else if (near >= 0.6) maxOf(score(query, title), 0.6 + 0.4 * near) else score(query, title))
        }.filter { it.second >= threshold }.sortedByDescending { it.second }
        val top = scored.firstOrNull()?.second ?: return emptyList()
        return scored.filter { it.second >= top - 0.12 }.take(limit).map { it.first }
    }
}
