package app.iris.assistant

/**
 * The core's name of the action that shows what the phone's own answer showed. The model is told it in place of an answer that stays
 * private, so that it can look for itself when "und übermorgen?" follows. Null when no action shows the same.
 */
internal object PhoneLookup {
    fun action(log: TurnLog): String? = log.action.ifBlank { log.skills.firstNotNullOfOrNull { BY_SKILL[it] } }

    private val BY_SKILL = mapOf(
        "weather" to "weather.show", "calendar" to "calendar.show", "calendar_query" to "calendar.show", "overview" to "day.overview",
        "untis" to "school.timetable", "playing" to "music.playing",
    )
}
