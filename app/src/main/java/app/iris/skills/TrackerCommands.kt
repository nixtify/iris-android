package app.iris.skills

import java.text.Normalizer
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import org.stypox.dicio.iris.dialogue.DialogReply
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.nluRegex

/** What the user asked of the tracker. */
sealed interface TrackerRequest {
    /** Episodes airing on [date] from the user's watching list. */
    data class Airing(val date: LocalDate, val label: String) : TrackerRequest
    data object Next : TrackerRequest
    data object Behind : TrackerRequest
    data class Title(val query: String) : TrackerRequest
}

/** Recognises anime questions in German and English. Pure. */
object TrackerCommands {
    private val subject = nluRegex("\\b(?:anime|animes|animes?|serie|serien|folge|folgen|episode|episodes|show|shows)\\b")
    private val behind = nluRegex("\\b(?:noch nicht (?:geschaut|gesehen|angeschaut|gekuckt|gekuckt)|muss ich noch (?:schauen|gucken|sehen|kucken)|hinterher|rückstand|rueckstand|nachholen|behind|catch up|haven t watched|have not watched|still (?:have )?to watch|left to watch|noch schauen|noch gucken|noch sehen)\\b")
    private val airing = nluRegex("\\b(?:kommt|kommen|erscheint|erscheinen|läuft|laufen|raus|heraus|airs?|airing|release|releases|released|out|new episodes?)\\b")
    private val next = nluRegex("\\b(?:nächste|nächster|nächsten|next)\\b")
    private val watchable = nluRegex("\\b(?:kann ich|gibt es|gibts|can i|is there)\\b.*\\b(?:schauen|gucken|sehen|watch)\\b")

    fun parse(raw: String, language: String, today: LocalDate = LocalDate.now()): TrackerRequest? {
        if (language !in setOf("de", "en") || raw.length > 160) return null
        // Calendar, school and timetable questions are not about anime.
        if (Regex("(?iu)\\b(?:calendar|kalender|timetable|stundenplan|schedule|termine?|appointments?|untis|school|schule|homework|hausaufgaben|wecker|alarm)\\b").containsMatchIn(raw)) return null
        // "Show me my next room" contains a verb, not a television show.
        val t = DialogReply.normalize(raw).replace(nluRegex("^show(?: me)?\\s+"), "")
        if (!subject.containsMatchIn(t) && !watchable.containsMatchIn(t)) {
            // "When does Attack on Titan come out?" names no subject word; the title itself is the subject.
            return specific(raw)?.let { TrackerRequest.Title(it) }
        }
        if (behind.containsMatchIn(t)) return TrackerRequest.Behind
        specific(raw)?.let { return TrackerRequest.Title(it) }
        if (next.containsMatchIn(t) && (airing.containsMatchIn(t) || subject.containsMatchIn(t))) return TrackerRequest.Next
        if (airing.containsMatchIn(t) || watchable.containsMatchIn(t) || DateExtractor.extract(t, today).slot != null) {
            val slot = DateExtractor.extract(t, today).slot
            val date = slot?.date ?: today
            val label = when (date) {
                today -> if (language == "de") "heute" else "today"
                today.plusDays(1) -> if (language == "de") "morgen" else "tomorrow"
                today.plusDays(2) -> if (language == "de") "übermorgen" else "the day after tomorrow"
                else -> date.toString()
            }
            return TrackerRequest.Airing(date, label)
        }
        return null
    }

    /** "when does X air" / "wann kommt X raus": the title X, or null. */
    private fun specific(raw: String): String? {
        val m = Regex("(?i)^(?:wann|when)\\s+(?:kommt|erscheint|kommen|läuft|does|will|is|ist)\\s+(?:der\\s+|die\\s+|das\\s+|the\\s+)?(?:anime\\s+|serie\\s+|show\\s+)?(.{3,80}?)\\s*(?:raus|heraus|aus|air|release|out|erscheint|erscheinen|kommen|come out|rauskommt)?\\s*\\??$").find(raw.trim())
            ?: return null
        val title = m.groupValues[1].replace(Regex("(?i)\\b(?:raus|heraus|air|airing|out|release|released)$"), "").trim()
        // "the next anime" and "tomorrow" are not titles.
        if (title.length < 3 || nluRegex("^(?:der |die |das |the )?(?:nächste|nächster|nächsten|next|heute|morgen|today|tomorrow|übermorgen)\\b").containsMatchIn(DialogReply.normalize(title))) return null
        return title
    }
}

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
