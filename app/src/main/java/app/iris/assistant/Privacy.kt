package app.iris.assistant

/**
 * What may be written to the conversation log and handed to the online AI as "recent turns".
 * Personal answers (school data, places, calendar, tasks, contacts, saved facts, anime lists) are replaced by a marker, so neither
 * the on-device log (which is exported and shared for improving Iris) nor a cloud provider ever sees them.
 */
object Privacy {
    const val HIDDEN = "[privat]"
    const val PLACE = "<Ort>"

    /** Skills whose ANSWER contains personal data. */
    private val privateAnswers = setOf(
        "local", "untis", "weather", "calendar_query", "calendar_create", "tasks", "tracker", "call", "navigation", "memory", "agent",
    )
    /** Skills whose QUESTION itself contains personal data (names, facts, titles, what is searched or listened to), so the wording is hidden too. */
    private val privateQuestions = setOf("agent", "local", "calendar_create", "tasks", "call", "navigation", "memory", "search", "lyrics", "translation", "tracker", "favorite", "favorites")

    /** Words after a preposition that are not a place ("for the next week"). */
    private val notPlace = Regex("(?iu)^(?:the|a|an|next|this|that|today|tomorrow|tonight|now|me|my|us|den|dem|der|die|das|ein\\w*|nächste\\w*|diese\\w*|morgen|heute|übermorgen|jetzt|mich|mir|uns|week|woche|weekend|wochenende|all|alle\\w*)\\b")
    private val afterPreposition = Regex("(?iu)\\b(in|im|bei|für|fuer|at|for|near|nach|von|from)\\s+(\\p{L}[\\p{L}\\-']{1,40}(?:\\s\\p{Lu}[\\p{L}\\-']+)?)")

    /** Whatever follows a place preposition and is not a time word is taken as a place and masked, even when the place name was not recognised as one. */
    private fun maskPlaces(text: String): String = afterPreposition.replace(text) { m -> if (notPlace.containsMatchIn(m.groupValues[2])) m.value else m.groupValues[1] + " " + PLACE }

    fun answer(skill: String, text: String, inDialog: Boolean): String = if (inDialog || skill in privateAnswers) HIDDEN else text

    fun question(skill: String, text: String, inDialog: Boolean, places: Collection<String>): String {
        if (inDialog || skill in privateQuestions) return HIDDEN
        val known = places.filter { it.isNotBlank() }.fold(text) { acc, place -> acc.replace(Regex(Regex.escape(place.trim()), RegexOption.IGNORE_CASE), PLACE) }
        return if (skill == "weather") maskPlaces(known) else known
    }
}
