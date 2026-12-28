package app.iris.assistant

import app.iris.agent.AgentResult

/**
 * What may be written to the conversation log and handed to the online AI as "recent turns".
 * Personal answers (school data, places, calendar, tasks, contacts, saved facts, anime lists) are replaced by a marker, so neither
 * the on-device log (which is exported and shared for improving Iris) nor a cloud provider ever sees them.
 */
object Privacy {
    const val HIDDEN = "[privat]"
    const val PLACE = "<Ort>"

    /** Not a skill: the line answered a question of Iris's ("Wie soll der Termin heißen?"), so both sides may name anything. */
    const val DIALOG = "dialog"
    /** Iris's own reminders, timers, lists and notes, and the phone's notifications. */
    const val LOCAL = "local"
    /** What the user listens to right now. */
    private const val PLAYING = "playing"

    /** Skills whose QUESTION itself contains personal data (names, facts, titles, what is searched or listened to). */
    private val privateQuestions = setOf(DIALOG, LOCAL, "calendar_create", "tasks", "call", "navigation", "memory", "search", "lyrics", "translation", "tracker", "favorite", "favorites")
    /** Skills whose ANSWER contains personal data: every one with a private question, because the answer names what was asked for, and those whose question alone tells nothing. */
    private val privateAnswers = privateQuestions + setOf("untis", "weather", "calendar", "calendar_query", "overview", "organize", PLAYING)

    /** Words after a preposition that are not a place ("for the next week"). */
    private val notPlace = Regex("(?iu)^(?:the|a|an|next|this|that|today|tomorrow|tonight|now|me|my|us|den|dem|der|die|das|ein\\w*|nächste\\w*|diese\\w*|morgen|heute|übermorgen|jetzt|mich|mir|uns|week|woche|weekend|wochenende|all|alle\\w*)\\b")
    private val afterPreposition = Regex("(?iu)\\b(in|im|bei|für|fuer|at|for|near|nach|von|from)\\s+(\\p{L}[\\p{L}\\-']{1,40}(?:\\s\\p{Lu}[\\p{L}\\-']+)?)")

    /** Whatever follows a place preposition and is not a time word is taken as a place and masked, even when the place name was not recognised as one. */
    private fun maskPlaces(text: String): String = afterPreposition.replace(text) { m -> if (notPlace.containsMatchIn(m.groupValues[2])) m.value else m.groupValues[1] + " " + PLACE }

    /** The skill whose data an answer of the core holds: its entries are the user's own words, the clock and the volume are not. */
    fun ofCore(skill: String, intent: String): String = when {
        intent == "web_search" -> "search"
        intent == PLAYING -> PLAYING
        skill in setOf("reminder", "lists", "notes", "timer") || intent == "undo" || intent in setOf("notifications", "reply") -> LOCAL
        else -> "core"
    }

    /** Actions of the model that tell nothing personal, by their module; every other action counts as private until it is listed here. */
    private val publicModules = setOf("alarm", "app", "battery", "calculator", "clock", "convert", "device", "flashlight", "joke", "research", "settings", "song", "stopwatch", "translate")

    /** The skill whose data an action of the model holds ([id] is the core's, such as `school.timetable`). */
    fun ofAction(id: String): String = when (val module = id.substringBefore('.')) {
        "school" -> "untis"
        "calendar" -> if (id == "calendar.event") "calendar_create" else "calendar_query"
        "day" -> "overview"
        "music" -> if (id == "music.playing") PLAYING else "agent"
        "task" -> "tasks"
        "anime" -> "tracker"
        "weather", "call", "navigation", "memory", "lyrics", "search", "favorite" -> module
        "reminder", "list", "note", "tag", "timer", "entry", "notification" -> LOCAL
        in publicModules -> "agent"
        else -> DIALOG
    }

    /** The places an action of the model names in its arguments. */
    fun places(action: AgentResult.Action): List<String> =
        listOf("place", "to", "destination").mapNotNull { name -> action.args.optString(name).takeIf { it.isNotBlank() && !action.args.isNull(name) } }

    /** [text] as it may be kept, when it holds data of [skills]. */
    fun answer(skills: Collection<String>, text: String): String = if (skills.any { it in privateAnswers }) HIDDEN else text

    fun question(skills: Collection<String>, text: String, places: Collection<String>): String {
        if (skills.any { it in privateQuestions }) return HIDDEN
        val known = places.filter { it.isNotBlank() }.fold(text) { acc, place -> acc.replace(Regex(Regex.escape(place.trim()), RegexOption.IGNORE_CASE), PLACE) }
        return if ("weather" in skills) maskPlaces(known) else known
    }
}
