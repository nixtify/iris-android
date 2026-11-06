package org.stypox.dicio.iris.nlu

/**
 * Pure reading of short follow-up sentences that only make sense with the turn before: "and after that?", "and after biology?",
 * "which room?", "say that again". The caller decides whether a context exists; this only recognises the shape.
 */
object FollowUps {
    sealed interface Kind {
        data object After : Kind
        data class AfterSubject(val subject: String) : Kind
        data object Where : Kind
        data object Repeat : Kind
    }

    private val repeat = Regex("(?iu)^(?:bitte )?(?:nochmal|noch einmal|noch mal|wiederhole(?: das)?|sag das (?:nochmal|noch einmal)|once more|again|repeat(?: that)?|say that again|come again)\\W*$")
    private val where = Regex("(?iu)^(?:und )?(?:in )?(?:welchem |welcher |welchen )?(?:raum|wo)\\b.{0,20}$|^(?:and )?(?:which )?(?:room|where)\\b.{0,20}$")
    private val afterSubject = Regex("(?iu)\\b(?:nach|after)\\s+(?:dem |der |den |the |dem fach |der stunde )?(\\p{L}{3,})")
    private val after = Regex("(?iu)\\b(?:danach|nachher|anschließend|anschliessend|afterwards|after that|and then|und dann|als nächstes|what comes next|what is next|the one after|next one)\\b|^dann\\W*$|^und (?:die )?nächste\\W*$")

    fun detect(text: String): Kind? {
        val t = text.trim().trimEnd('?', '.', '!', ' ')
        if (t.split(Regex("\\s+")).size > 8) return null
        if (repeat.containsMatchIn(t)) return Kind.Repeat
        if (where.containsMatchIn(t)) return Kind.Where
        afterSubject.find(t)?.let { m -> val w = m.groupValues[1]; if (w.lowercase() !in setOf("hause", "home", "dem", "der", "that", "dann", "dass", "this", "all")) return Kind.AfterSubject(w) }
        if (after.containsMatchIn(t)) return Kind.After
        return null
    }
}
