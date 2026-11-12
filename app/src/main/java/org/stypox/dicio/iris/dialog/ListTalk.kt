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
    enum class Attr { ROOM, TIME, TEACHER, LENGTH, SUBJECT, DUE, WHAT }
    data class Ask(val nav: Nav?, val attr: Attr?)

    internal val ordinalWords = mapOf(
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
    private val due = Regex("(?iu)\\b(?:bis wann|fällig|faellig|abgabe|abgeben|deadline|due|hand in|handed in)\\b")
    private val what = Regex("(?iu)\\b(?:was genau|worum|um was|what exactly|details|aufgabe selbst|what is it about|was steht)\\b")
    private val subject = Regex("(?iu)\\b(?:welches fach|was für ein fach|what subject|which subject|what lesson|welche stunde)\\b")
    private val afterSubj = Regex("(?iu)\\b(?:nach|after)\\s+(?:dem |der |den |the )?(\\p{L}{3,})")

    private val pointer = Regex("(?iu)\\b(?:that|this|it|the one|there|das|dem|diese[rsnm]?|dort|dabei|dafür|davon)\\b|^(?:und|and)\\b")
    private val fresh = Regex("(?iu)\\b(?:next|nächste[nrsm]?|now|jetzt|current|aktuell\\w*|today|heute|tomorrow|morgen|go|gehen|hin|have to|muss|must|need)\\b")
    private fun pointsBack(t: String) = pointer.containsMatchIn(t) || (t.split(Regex("\\s+")).size <= 3 && !fresh.containsMatchIn(t))

    private fun key(title: String): String = Normalizer.normalize(title).split(' ').firstOrNull { it.length >= 4 }?.take(5) ?: Normalizer.normalize(title).take(5)

    // --- the NETWORK decides the kind of navigation and attribute; these only read the VALUE out of the sentence (which ordinal, which subject) ---

    fun navOf(label: String, text: String, items: List<Entity>): Nav? = when (label) {
        "after" -> Nav.After; "before" -> Nav.Before; "first" -> Nav.First; "last" -> Nav.Last
        "nth" -> ordinalIn(text)?.let { Nav.Ordinal(it) }
        "subject" -> subjectIn(text, items)?.let { Nav.Subject(it) }
        "after_subject" -> (afterSubj.find(text)?.groupValues?.get(1) ?: subjectIn(text, items))?.let { Nav.AfterSubject(it) }
        else -> null
    }

    fun attrOf(label: String): Attr? = when (label) {
        "room" -> Attr.ROOM; "time" -> Attr.TIME; "teacher" -> Attr.TEACHER; "length" -> Attr.LENGTH; "subject" -> Attr.SUBJECT; "due" -> Attr.DUE; "what" -> Attr.WHAT; else -> null
    }

    fun ordinalIn(text: String): Int? {
        val raw = text.lowercase()
        ordinalWords.entries.firstOrNull { Regex("\\b${it.key}\\b").containsMatchIn(raw) }?.let { return it.value }
        return Regex("(?:^|\\s)(\\d{1,2})\\.?(?:\\s|$)").find(raw)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun subjectIn(text: String, items: List<Entity>): String? {
        val n = Normalizer.normalize(text).split(' ')
        return items.firstOrNull { e -> val k = key(e.title); k.length >= 3 && n.any { w -> w.length >= 3 && (w.startsWith(k) || k.startsWith(w.take(5)) && w.length >= 4) } }?.title
    }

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
            due.containsMatchIn(t) -> Attr.DUE
            what.containsMatchIn(t) -> Attr.WHAT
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
    fun say(e: Entity, ask: Ask, de: Boolean): String = when (e.type) {
        "homework" -> sayHomework(e, ask, de)
        "exam" -> sayExam(e, ask, de)
        "anime" -> sayAnime(e, ask, de)
        "event" -> withLead(ask, de, e.title + (e.attrs["time"]?.let { if (de) " um $it" else " at $it" } ?: if (de) " (ganztägig)" else " (all day)") + ".")
        "weatherday" -> withLead(ask, de, e.title + ": " + e.attrs["condition"].orEmpty() + (e.attrs["high"]?.takeIf { it.isNotBlank() }?.let { if (de) ", bis $it" else ", up to $it" } ?: "") + (e.attrs["low"]?.takeIf { it.isNotBlank() }?.let { if (de) ", nachts $it" else ", night $it" } ?: "") + (e.attrs["rain"]?.takeIf { it.isNotBlank() }?.let { if (de) ", Regen $it %" else ", rain $it %" } ?: "") + ".")
        "task" -> withLead(ask, de, e.title + (e.attrs["due"]?.takeIf { it.isNotBlank() }?.let { if (de) ", fällig $it" else ", due $it" } ?: "") + ".")
        else -> sayLesson(e, ask, de)
    }

    private fun lead(ask: Ask, de: Boolean) = when (ask.nav) {
        Nav.After, is Nav.AfterSubject -> if (de) "Danach" else "After that"
        Nav.Before -> if (de) "Davor" else "Before that"
        Nav.First -> if (de) "Die erste" else "The first"
        Nav.Last -> if (de) "Die letzte" else "The last"
        is Nav.Ordinal -> if (de) "Die ${ask.nav.n}." else "Number ${ask.nav.n}"
        else -> ""
    }
    private fun withLead(ask: Ask, de: Boolean, s: String) = lead(ask, de).let { if (it.isEmpty()) s else "$it: $s" }

    private fun sayHomework(e: Entity, ask: Ask, de: Boolean): String {
        val due = e.attrs["due"].orEmpty(); val text = e.attrs["text"].orEmpty()
        return withLead(ask, de, when (ask.attr) {
            Attr.DUE, Attr.TIME -> if (due.isBlank()) (if (de) "${e.title}: kein Abgabetermin eingetragen." else "${e.title}: no due date listed.") else (if (de) "${e.title}: fällig $due." else "${e.title}: due $due.")
            Attr.WHAT, null -> (if (de) "${e.title}: $text" else "${e.title}: $text") + if (due.isNotBlank()) (if (de) " (fällig $due)" else " (due $due)") else ""
            Attr.SUBJECT -> e.title
            else -> if (de) "Dazu steht bei ${e.title} nichts." else "Nothing is listed for that."
        })
    }

    private fun sayExam(e: Entity, ask: Ask, de: Boolean): String {
        val a = e.attrs
        val whenText = listOfNotNull(a["day"], a["start"]?.let { s -> a["end"]?.let { "$s–$it" } ?: s }).joinToString(" ")
        return withLead(ask, de, when (ask.attr) {
            Attr.ROOM -> a["rooms"]?.takeIf { it.isNotBlank() }?.let { if (de) "${e.title}: Raum $it." else "${e.title}: room $it." } ?: (if (de) "Für ${e.title} ist kein Raum eingetragen." else "No room is listed for ${e.title}.")
            Attr.TIME, Attr.DUE -> if (de) "${e.title}: $whenText." else "${e.title}: $whenText."
            Attr.SUBJECT -> e.title
            else -> (if (de) "${e.title}: $whenText" else "${e.title}: $whenText") + (a["rooms"]?.takeIf { it.isNotBlank() }?.let { if (de) ", Raum $it" else ", room $it" } ?: "") + "."
        })
    }

    private fun sayAnime(e: Entity, ask: Ask, de: Boolean): String {
        val a = e.attrs
        val ep = a["episode"]; val time = a["time"]
        return withLead(ask, de, when (ask.attr) {
            Attr.TIME, Attr.DUE -> if (time != null) (if (de) "${e.title}${ep?.let { " Folge $it" }.orEmpty()}: $time." else "${e.title}${ep?.let { " episode $it" }.orEmpty()}: $time.") else (if (de) "Zu ${e.title} habe ich keine Zeit." else "I have no time for ${e.title}.")
            Attr.SUBJECT, Attr.WHAT -> e.title
            else -> (ep?.let { if (de) "${e.title}: Folge $it" else "${e.title}: episode $it" } ?: e.title) + (time?.let { " · $it" } ?: "") + (a["progress"]?.let { if (de) " (du bist bei Folge $it)" else " (you are at episode $it)" } ?: "")
        })
    }

    private fun sayLesson(e: Entity, ask: Ask, de: Boolean): String {
        val a = e.attrs
        val subject = a["spoken"] ?: e.title
        val whenWord = a["day"].orEmpty()
        val start = a["start"].orEmpty(); val end = a["end"].orEmpty()
        val cancelled = a["mark"] == "CANCELLED"
        fun withLead(s: String) = withLead(ask, de, s)
        if (cancelled && ask.attr != Attr.SUBJECT) return withLead(if (de) "$subject $whenWord ($start) fällt aus." else "$subject $whenWord ($start) is cancelled.")
        return when (ask.attr) {
            Attr.ROOM -> withLead(a["room"]?.takeIf { it.isNotBlank() }?.let { if (de) "$subject ist in Raum $it." else "$subject is in room $it." } ?: (if (de) "Für $subject ist kein Raum eingetragen." else "No room is listed for $subject."))
            Attr.TIME -> withLead(if (de) "$subject beginnt $whenWord um $start und endet um $end." else "$subject starts $whenWord at $start and ends at $end.")
            Attr.TEACHER -> withLead(a["teacher"]?.takeIf { it.isNotBlank() }?.let { if (de) "$subject hast du bei $it." else "$subject is with $it." } ?: (if (de) "Für $subject ist keine Lehrkraft eingetragen." else "No teacher is listed for $subject."))
            Attr.LENGTH -> withLead(a["minutes"]?.let { if (de) "$subject dauert $it Minuten." else "$subject lasts $it minutes." } ?: (if (de) "Die Dauer kenne ich nicht." else "I do not know the length."))
            Attr.SUBJECT -> withLead(subject)
            Attr.DUE, Attr.WHAT -> withLead(subject)
            null -> withLead(buildString {
                append(if (de) "$subject $whenWord von $start bis $end" else "$subject $whenWord from $start to $end")
                a["room"]?.takeIf { it.isNotBlank() }?.let { append(if (de) ", Raum $it" else ", room $it") }
                a["teacher"]?.takeIf { it.isNotBlank() }?.let { append(if (de) ", bei $it" else ", with $it") }
                append('.')
            })
        }
    }
}
