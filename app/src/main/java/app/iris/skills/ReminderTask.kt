package app.iris.skills

/**
 * "Remind me to call the plumber" is a TASK (handed to the task app), not a calendar entry and not a phone call.
 * [parse] returns the task title when a sentence is phrased as a reminder; the caller asks "when?" if no time is in it.
 */
object ReminderTask {
    private val lead = Regex(
        "(?iu)^(?:bitte\\s+|please\\s+|hey\\s+|iris\\s+)*(?:" +
            "remind me (?:to|about|of)\\s+|remind me that i (?:have to|need to|must)\\s+|don't let me forget (?:to\\s+)?|do not let me forget (?:to\\s+)?|" +
            "erinner(?:e)? mich (?:bitte\\s+)?(?:daran|dran),?\\s+|erinner(?:e)? mich (?:bitte\\s+)?(?:an|um)\\s+|lass mich (?:bitte\\s+)?nicht vergessen,?\\s+(?:zu\\s+)?|vergiss nicht,?\\s+|ich (?:muss|sollte) (?:daran denken|dran denken),?\\s+" +
            ")(.{2,120})$"
    )
    /** The title with the German "... zu tun" infinitive tail left as spoken; null when the sentence is not a reminder. */
    fun title(input: String): String? {
        val t = input.trim().trimEnd('.', '!', '?')
        val m = lead.matchEntire(t) ?: return null
        return m.groupValues[1].trim().takeIf { it.length >= 2 }
    }
}
