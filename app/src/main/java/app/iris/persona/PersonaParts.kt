package app.iris.persona

/** A piece of a character's text as a preview shows it: the character itself ([step] is null) or one step of a slider. */
data class PersonaPart(
    /** The slider and the number of the step, so that the same piece of another version is found. */
    val place: Pair<String, Int>?,
    val name: String, val step: String?, val isDefault: Boolean,
    /** What the model reads; empty when the step adds nothing. */
    val text: String,
    val about: String?, val example: String?, val mayDecline: Boolean,
)

/** One piece before and now; [old] is null for a new one, [now] for one that is gone. */
data class PartChange(val old: PersonaPart?, val now: PersonaPart?) {
    enum class Kind { SAME, NEW, CHANGED, REMOVED }
    val kind: Kind get() = when { old == null -> Kind.NEW; now == null -> Kind.REMOVED; old == now -> Kind.SAME; else -> Kind.CHANGED }
}

/** Everything a character brings along, in the order the menu has it. */
fun Persona.parts(): List<PersonaPart> = listOf(PersonaPart(null, name, null, false, text, null, null, false)) + dials.flatMap { dial ->
    dial.steps.mapIndexed { i, step -> PersonaPart(dial.id to i, dial.label, step.label, i == dial.default, step.text, step.about, step.example, step.mayDecline) }
}

/** What becomes of each piece when [now] takes the place of [old]. The ones that are gone come last. */
fun partChanges(old: Persona?, now: Persona?): List<PartChange> {
    val before = old?.parts().orEmpty()
    val after = now?.parts().orEmpty()
    return after.map { part -> PartChange(before.firstOrNull { it.place == part.place }, part) } +
        before.filter { part -> after.none { it.place == part.place } }.map { PartChange(it, null) }
}
