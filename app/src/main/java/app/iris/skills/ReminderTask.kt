package app.iris.skills

/**
 * "Remind me to call the plumber" is a TASK (handed to the task app), not a calendar entry and not a phone call.
 * [parse] reads the title and, if the sentence already carries one, the time words ("in two days"); the caller asks "when?" otherwise.
 */
object ReminderTask {
    /** [title] is blank for a bare "remind me" (Iris then asks what); [whenText] is null when the sentence names no time. */
    data class Reminder(val title: String, val whenText: String?)

    private val fillers = Regex("(?iu)\\b(?:uh|um|uhm|äh|ähm|hmm)\\b,?\\s*")
    private val polite = Regex("(?iu)^(?:(?:hey|hi|hallo)\\s+iris,?\\s+)?(?:(?:can|could|would|will) you(?: please)?\\s+|please\\s+|bitte\\s+|kannst du(?: mir)?(?: bitte)?\\s+|könntest du(?: mir)?(?: bitte)?\\s+|iris,?\\s+)*")
    private const val TIME_EN = "(?:in|on|at|by|next|this|tomorrow|today|tonight|every|after)\\b"
    private const val TIME_DE = "(?:in|am|um|bis|nächste[nrsm]?|diese[nrsm]?|morgen|heute|übermorgen|heute abend|jeden|jede|montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag)\\b"
    private val enBare = Regex("(?iu)^remind me$")
    private val enTime = Regex("(?iu)^remind me\\s+($TIME_EN.*?)\\s+(?:to|that i (?:have to|need to|must|should))\\s+(.{2,120})$")
    private val enPlain = Regex("(?iu)^(?:remind me (?:to|about|of|that i (?:have to|need to|must|should))|don't let me forget(?: to)?|do not let me forget(?: to)?)\\s+(.{2,120})$")
    private val deBare = Regex("(?iu)^erinner(?:e)? mich$")
    private val deTime = Regex("(?iu)^erinner(?:e)? mich\\s+($TIME_DE.*?)\\s+(?:daran|dran),?\\s+(.{2,120})$")
    private val dePlain = Regex("(?iu)^(?:erinner(?:e)? mich (?:daran|dran),?|erinner(?:e)? mich (?:an|um)|lass mich (?:bitte )?nicht vergessen,?(?: zu)?|vergiss nicht,?|ich (?:muss|sollte) (?:daran|dran) denken,?)\\s+(.{2,120})$")

    fun parse(input: String): Reminder? {
        var t = input.trim().replace(fillers, "").trim().trimEnd('.', '!', '?').trim()
        t = t.replace(polite, "").trim()
        if (enBare.matches(t) || deBare.matches(t)) return Reminder("", null)
        (enTime.matchEntire(t) ?: deTime.matchEntire(t))?.let { return Reminder(it.groupValues[2].trim(), it.groupValues[1].trim()) }
        (enPlain.matchEntire(t) ?: dePlain.matchEntire(t))?.let { return Reminder(it.groupValues[1].trim(), null) }
        return null
    }

    /** Kept for callers that only need the title. */
    fun title(input: String): String? = parse(input)?.title?.takeIf { it.isNotBlank() }
}
