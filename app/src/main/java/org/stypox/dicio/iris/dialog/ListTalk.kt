package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.Normalizer

/**
 * Questions about things Iris just showed, answered from what it remembers instead of asking the school server again:
 * "and after that?", "which room?", "who teaches that?", "the third one", "and maths?", "how long is it?".
 * A question has a navigation part (which item) and an attribute part (what about it); either may be missing.
 */
object ListTalk {
    sealed interface Nav {
        data object After : Nav
        data object Before : Nav
        data object First : Nav
        data object Last : Nav
        data class Ordinal(val n: Int) : Nav
        data class AfterSubject(val subject: String) : Nav
        data class Subject(val subject: String) : Nav
    }
    enum class Attr { ROOM, TIME, TEACHER, LENGTH, SUBJECT }
    data class Ask(val nav: Nav?, val attr: Attr?)

    private val ordinalWords = mapOf(
        "erste" to 1, "ersten" to 1, "zweite" to 2, "zweiten" to 2, "dritte" to 3, "dritten" to 3, "vierte" to 4, "vierten" to 4, "fünfte" to 5, "fünften" to 5,
        "sechste" to 6, "sechsten" to 6, "siebte" to 7, "siebten" to 7, "achte" to 8, "achten" to 8,
        "first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5, "sixth" to 6, "seventh" to 7, "eighth" to 8,
    )
    private val after = Regex("(?iu)\\b(?:danach|nachher|anschließend|anschliessend|afterwards|after that|and then|und dann|next one|the one after|and next)\\b|^dann\\W*$|^und (?:die )?nächste\\W*$|^(?:und )?die nächste\\b")
    private val before = Regex("(?iu)\\b(?:davor|vorher|zuvor|vorherige[nrs]?|before that|the one before|previous one|and before|earlier one)\\b")
    private val room = Regex("(?iu)\\b(?:raum|zimmer|room|where|wo)\\b")
    private val time = Regex("(?iu)\\b(?:wann|um wie viel uhr|um wieviel uhr|ab wann|bis wann|beginn|anfang|ende|what time|when|until when|starts?|ends?)\\b")
    private val teacher = Regex("(?iu)\\b(?:wer|lehrer|lehrerin|unterrichtet|who|teacher|teaches)\\b")
    private val length = Regex("(?iu)\\b(?:wie lange|dauer|how long|duration)\\b")
    private val subject = Regex("(?iu)\\b(?:welches fach|was für ein fach|what subject|which subject|what lesson|welche stunde)\\b")
    private val afterSubj = Regex("(?iu)\\b(?:nach|after)\\s+(?:dem |der |den |the )?(\\p{L}{3,})")

    private val pointer = Regex("(?iu)\\b(?:that|this|it|the one|there|das|dem|diese[rsnm]?|dort|dabei|dafür|davon)\\b|^(?:und|and)\\b")
    private val fresh = Regex("(?iu)\\b(?:next|nächste[nrsm]?|now|jetzt|current|aktuell\\w*|today|heute|tomorrow|morgen|go|gehen|hin|have to|muss|must|need)\\b")
    private fun pointsBack(t: String) = pointer.containsMatchIn(t) || (t.split(Regex("\\s+")).size <= 3 && !fresh.containsMatchIn(t))

    private fun key(title: String): String = Normalizer.normalize(title).split(' ').firstOrNull { it.length >= 4 }?.take(5) ?: Normalizer.normalize(title).take(5)

    /** @return null when the sentence is not about the shown list. [items] lets a subject word ("und Mathe?") match what was shown. */
    fun detect(text: String, items: List<Entity>): Ask? {
        val t = text.trim().trimEnd('?', '.', '!', ' ')
        if (t.isEmpty() || t.split(Regex("\\s+")).size > 9) return null
        val n = Normalizer.normalize(t)
        var nav: Nav? = null
        afterSubj.find(t)?.let { m ->
            val w = m.groupValues[1]
            if (items.any { key(it.title) == w.lowercase().take(5) || it.title.lowercase().contains(w.lowercase().take(5)) }) nav = Nav.AfterSubject(w)
        }
        if (nav == null) {
            val ordinal = Regex("(?iu)\\b(?:die |der |das |the )?(${ordinalWords.keys.joinToString("|")}|\\d{1,2})\\.?\\s*(?:stunde|lesson|class|one)?\\b").findAll(t)
                .mapNotNull { m -> ordinalWords[m.groupValues[1].lowercase()] ?: m.groupValues[1].toIntOrNull()?.takeIf { m.value.contains(Regex("(?i)stunde|lesson|class|\\.")) } }.firstOrNull()
            when {
                Regex("(?iu)\\b(?:letzte[rnms]?|last)\\b").containsMatchIn(t) -> nav = Nav.Last
                ordinal != null -> nav = if (ordinal == 1 && Regex("(?iu)\\b(?:erste[rnms]?|first)\\b").containsMatchIn(t)) Nav.First else Nav.Ordinal(ordinal)
                before.containsMatchIn(t) -> nav = Nav.Before
                after.containsMatchIn(t) -> nav = Nav.After
            }
        }
        if (nav == null) {
            // "und Mathe?" / "welcher Raum in Englisch?": a word that names one of the shown items.
            items.firstOrNull { e -> val k = key(e.title); k.length >= 3 && n.split(' ').any { w -> w.length >= 3 && (w.startsWith(k) || k.startsWith(w.take(5)) && w.length >= 4) } }
                ?.let { nav = Nav.Subject(it.title) }
        }
        val attr = when {
            length.containsMatchIn(t) -> Attr.LENGTH
            subject.containsMatchIn(t) -> Attr.SUBJECT
            teacher.containsMatchIn(t) -> Attr.TEACHER
            time.containsMatchIn(t) -> Attr.TIME
            room.containsMatchIn(t) -> Attr.ROOM
            else -> null
        }
        if (nav == null && attr == null) return null
        // A bare attribute ("which room?") only refers to the shown item when it is short and asks for nothing fresh; "next room" or "where do I have to go now"
        // is a new request for the network, even right after a list.
        if (nav == null && !pointsBack(t)) return null
        return Ask(nav, attr)
    }

    /** The index of the item the question points at, or null if nothing fits. */
    fun target(ask: Ask, list: ShownList): Int? {
        val items = list.items
        val f = list.focus.takeIf { it in items.indices }
        return when (val nav = ask.nav) {
            null -> f
            Nav.After -> (f ?: -1).plus(1).takeIf { it in items.indices }
            Nav.Before -> (f ?: items.size).minus(1).takeIf { it in items.indices }
            Nav.First -> 0.takeIf { items.isNotEmpty() }
            Nav.Last -> items.lastIndex.takeIf { it >= 0 }
            is Nav.Ordinal -> (nav.n - 1).takeIf { it in items.indices }
            is Nav.Subject -> items.indices.firstOrNull { i -> items[i].title.equals(nav.subject, true) && i >= (f ?: 0) } ?: items.indexOfFirst { it.title.equals(nav.subject, true) }.takeIf { it >= 0 }
            is Nav.AfterSubject -> {
                val k = nav.subject.lowercase().take(5)
                val at = items.indices.firstOrNull { i -> i >= (f ?: 0) && items[i].title.lowercase().contains(k) } ?: items.indexOfFirst { it.title.lowercase().contains(k) }.takeIf { it >= 0 }
                at?.plus(1)?.takeIf { it in items.indices }
            }
        }
    }

    /** What to say about [e] for the asked attribute; lessons only know their own fields. */
    fun say(e: Entity, ask: Ask, de: Boolean): String {
        val a = e.attrs
        val subject = a["spoken"] ?: e.title
        val whenWord = a["day"].orEmpty()
        val start = a["start"].orEmpty(); val end = a["end"].orEmpty()
        val cancelled = a["mark"] == "CANCELLED"
        val lead = when (ask.nav) {
            Nav.After, is Nav.AfterSubject -> if (de) "Danach" else "After that"
            Nav.Before -> if (de) "Davor" else "Before that"
            Nav.First -> if (de) "Die erste" else "The first"
            Nav.Last -> if (de) "Die letzte" else "The last"
            is Nav.Ordinal -> if (de) "Die ${ask.nav.n}." else "Number ${ask.nav.n}"
            else -> ""
        }
        fun withLead(s: String) = if (lead.isEmpty()) s else "$lead: $s"
        if (cancelled && ask.attr != Attr.SUBJECT) return withLead(if (de) "$subject $whenWord ($start) fällt aus." else "$subject $whenWord ($start) is cancelled.")
        return when (ask.attr) {
            Attr.ROOM -> withLead(a["room"]?.takeIf { it.isNotBlank() }?.let { if (de) "$subject ist in Raum $it." else "$subject is in room $it." } ?: (if (de) "Für $subject ist kein Raum eingetragen." else "No room is listed for $subject."))
            Attr.TIME -> withLead(if (de) "$subject beginnt $whenWord um $start und endet um $end." else "$subject starts $whenWord at $start and ends at $end.")
            Attr.TEACHER -> withLead(a["teacher"]?.takeIf { it.isNotBlank() }?.let { if (de) "$subject hast du bei $it." else "$subject is with $it." } ?: (if (de) "Für $subject ist keine Lehrkraft eingetragen." else "No teacher is listed for $subject."))
            Attr.LENGTH -> withLead(a["minutes"]?.let { if (de) "$subject dauert $it Minuten." else "$subject lasts $it minutes." } ?: (if (de) "Die Dauer kenne ich nicht." else "I do not know the length."))
            Attr.SUBJECT -> withLead(subject)
            null -> withLead(buildString {
                append(if (de) "$subject $whenWord von $start bis $end" else "$subject $whenWord from $start to $end")
                a["room"]?.takeIf { it.isNotBlank() }?.let { append(if (de) ", Raum $it" else ", room $it") }
                a["teacher"]?.takeIf { it.isNotBlank() }?.let { append(if (de) ", bei $it" else ", with $it") }
                append('.')
            })
        }
    }
}
