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
        "untis", "weather", "calendar_query", "calendar_create", "tasks", "tracker", "call", "navigation", "memory",
    )
    /** Skills whose QUESTION itself contains personal data (names, facts, titles), so the wording is hidden too. */
    private val privateQuestions = setOf("calendar_create", "tasks", "call", "navigation", "memory")

    fun answer(skill: String, text: String, inDialog: Boolean): String = if (inDialog || skill in privateAnswers) HIDDEN else text

    fun question(skill: String, text: String, inDialog: Boolean, places: Collection<String>): String {
        if (inDialog || skill in privateQuestions) return HIDDEN
        return places.filter { it.isNotBlank() }.fold(text) { acc, place -> acc.replace(Regex(Regex.escape(place.trim()), RegexOption.IGNORE_CASE), PLACE) }
    }
}
