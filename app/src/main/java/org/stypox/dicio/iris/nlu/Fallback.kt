package org.stypox.dicio.iris.nlu

/**
 * What Iris does when the network is not sure enough to run a function. Instead of a random "sorry, I can't help" it says
 * WHY it cannot and what would help: a near miss becomes a question ("Meinst du Wecker oder Timer?"), a knowledge question says
 * that it needs the online AI, a fragment asks what it refers to, noise gets an example. Pure and deterministic (no random phrase).
 */
/** One scored guess of the network. */
data class Prediction(val label: String, val probability: Float, val margin: Float = 0f)

object Fallback {
    sealed interface Plan {
        data class Run(val label: String) : Plan
        data class Clarify(val first: String, val second: String) : Plan
        data class Suggest(val labels: List<String>) : Plan
        data object Knowledge : Plan
        data object Fragment : Plan
        data object Unknown : Plan
    }

    const val CUTOFF = 0.60f
    private val questionWord = Regex("(?iu)^(?:wer|was|wann|wo|wie|warum|wieso|weshalb|welche[rsnm]?|wieviel\\w*|who|what|when|where|why|how|which|whose|is|are|does|do|did|can|could)\\b")

    fun isQuestion(text: String): Boolean { val t = text.trim(); return t.endsWith("?") || questionWord.containsMatchIn(t) }
    fun wordCount(text: String): Int = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

    /**
     * [last] is the function of the previous turn. When the network is unsure and its runner-up IS the previous function, the sentence most
     * likely continues that conversation, so the two swap places (a context prior; it never overrides a confident guess).
     */
    fun plan(top0: List<Prediction>, text: String, last: String? = null): Plan {
        val top = if (last != null && top0.size >= 2 && top0[0].probability < CUTOFF && top0[1].label == last && top0[0].label != last && top0[1].probability >= 0.15f)
            listOf(top0[1]) + top0.filterIndexed { i, _ -> i != 1 } else top0
        val first = top.firstOrNull() ?: return if (wordCount(text) <= 2) Plan.Fragment else Plan.Unknown
        val second0 = top.getOrNull(1)
        val bothFunctional = second0 != null && second0.label != "none" && !first.label.startsWith("smalltalk") && !second0.label.startsWith("smalltalk")
        // Sure enough AND clearly ahead of the runner-up; a narrow win between two functions is asked back instead of guessed (fewer mix-ups).
        if (first.label != "none" && first.probability >= CUTOFF && !(bothFunctional && second0!!.probability >= 0.20f && first.probability - second0.probability < 0.25f)) return Plan.Run(first.label)
        val functional = top.filter { it.label != "none" && !it.label.startsWith("smalltalk") && it.probability >= 0.12f }
        val second = top.getOrNull(1)
        if (first.label != "none" && second != null && second.label != "none" && first.probability >= 0.30f && second.probability >= 0.20f && first.probability - second.probability < 0.25f)
            return Plan.Clarify(first.label, second.label)
        if (first.label == "none" || first.probability < 0.20f) {
            if (isQuestion(text) && wordCount(text) >= 3) return Plan.Knowledge
            if (wordCount(text) <= 3) return Plan.Fragment
        }
        if (functional.isNotEmpty()) return Plan.Suggest(functional.take(2).map { it.label })
        return if (isQuestion(text)) Plan.Knowledge else Plan.Unknown
    }

    /** Plain names of what a label does, for questions back to the user. */
    fun name(label: String, de: Boolean): String = (if (de) DE else EN)[label] ?: label.replace('_', ' ')

    fun message(plan: Plan, de: Boolean, onlineConfigured: Boolean, lastTopic: String? = null): String = when (plan) {
        is Plan.Clarify -> if (de) "Meinst du ${name(plan.first, true)} oder ${name(plan.second, true)}?" else "Do you mean ${name(plan.first, false)} or ${name(plan.second, false)}?"
        is Plan.Suggest -> {
            val names = plan.labels.map { name(it, de) }
            if (de) "Ich bin nicht sicher, was du genau willst. Meinst du ${names.joinToString(" oder ")}? Sag es mir gern noch einmal etwas genauer."
            else "I am not sure what exactly you want. Do you mean ${names.joinToString(" or ")}? Say it once more, a bit more precisely."
        }
        Plan.Knowledge ->
            if (onlineConfigured) (if (de) "Das ist eine Wissensfrage, ich frage dafür die Online-KI." else "That is a knowledge question, so I ask the online AI.")
            else if (de) "Das ist eine Wissensfrage. Dafür brauche ich die Online-KI, die ist aber nicht eingerichtet (Einstellungen, KI-Assistent). Offline kann ich Erinnerungen, Listen, Notizen, Timer, Wecker, Wetter, Kalender, Stundenplan, Anime, Musik, Anrufe, Navigation und mehr. Sag „Befehle“ für Beispiele."
            else "That is a knowledge question. I need the online AI for those and it is not set up (Settings, AI assistant). Offline I can do reminders, lists, notes, timers, alarms, weather, calendar, timetable, anime, music, calls, navigation and more. Say “commands” for examples."
        Plan.Fragment ->
            if (lastTopic != null) (if (de) "Das habe ich nur halb verstanden. Meinst du das zu „${name(lastTopic, true)}“? Sag zum Beispiel „und morgen?“ oder die ganze Frage." else "I only half got that. Do you mean it about “${name(lastTopic, false)}”? Say for example “and tomorrow?” or the whole question.")
            else if (de) "Das war mir zu kurz. Worum geht es? Zum Beispiel: „Stell einen Timer auf zehn Minuten“ oder „Wie wird das Wetter morgen?“."
            else "That was too short for me. What is it about? For example: “Set a timer for ten minutes” or “What is the weather tomorrow?”."
        Plan.Unknown ->
            if (de) "Das habe ich nicht verstanden. Sag es bitte anders, zum Beispiel: „Wann ist mein nächster Termin?“ oder „Erkennst du dieses Lied?“."
            else "I did not understand that. Please say it differently, for example: “When is my next appointment?” or “Do you recognise this song?”."
        is Plan.Run -> ""
    }

    private val DE = mapOf(
        "weather" to "das Wetter", "time" to "die Uhrzeit", "date" to "das Datum", "alarm_set" to "einen Wecker stellen", "alarm_next" to "deinen nächsten Wecker",
        "alarm_list" to "deine Wecker", "timer_set" to "einen Timer stellen", "timer_query" to "die Restzeit des Timers", "timer_cancel" to "den Timer abbrechen",
        "calendar_query" to "deine Termine", "calendar_create" to "einen Termin anlegen", "day_overview" to "deine Tagesübersicht", "tasks_create" to "eine Aufgabe anlegen",
        "tasks_list" to "deine Aufgaben", "school_timetable" to "deinen Stundenplan", "school_next_lesson" to "deine nächste Stunde", "school_room" to "deinen Raum",
        "school_exams" to "deine Klausuren", "school_homework" to "deine Hausaufgaben", "school_cancelled" to "Ausfälle in der Schule", "school_messages" to "Schulnachrichten",
        "anime_airing" to "Anime heute", "anime_next" to "deine nächste Anime-Folge", "anime_behind" to "Anime, bei denen du hinterher bist", "anime_title" to "einen Anime", "anime_progress" to "deinen Anime-Fortschritt eintragen", "anime_status" to "einen Anime-Status ändern", "anime_refresh" to "den Anime-Tracker aktualisieren", "anime_changes" to "verschobene Anime-Folgen",
        "music_play" to "Musik abspielen", "music_pause" to "die Musik pausieren", "music_next" to "das nächste Lied", "music_previous" to "das vorherige Lied", "song_recognize" to "ein Lied erkennen",
        "lyrics" to "einen Liedtext", "call" to "jemanden anrufen", "navigation" to "eine Navigation", "open_app" to "eine App öffnen", "search_web" to "eine Websuche", "translate" to "eine Übersetzung",
        "calculator" to "eine Rechnung", "battery" to "den Akkustand", "flashlight_on" to "die Taschenlampe einschalten", "flashlight_off" to "die Taschenlampe ausschalten",
        "system_settings" to "eine Einstellung ändern", "memory_remember" to "dir etwas merken", "memory_recall" to "dein Gedächtnis abfragen", "joke" to "einen Witz", "smalltalk" to "ein bisschen plaudern",
        "smalltalk_greeting" to "eine Begrüßung", "smalltalk_howareyou" to "wie es mir geht", "smalltalk_thanks" to "ein Danke", "smalltalk_farewell" to "eine Verabschiedung", "smalltalk_identity" to "wer ich bin",
        "smalltalk_help" to "was ich kann", "smalltalk_compliment" to "ein Kompliment", "smalltalk_love" to "eine Liebeserklärung", "smalltalk_insult" to "eine Beschimpfung", "smalltalk_feeling_bad" to "dass es dir schlecht geht", "smalltalk_feeling_good" to "dass es dir gut geht",
    )
    private val EN = mapOf(
        "weather" to "the weather", "time" to "the time", "date" to "the date", "alarm_set" to "setting an alarm", "alarm_next" to "your next alarm",
        "alarm_list" to "your alarms", "timer_set" to "setting a timer", "timer_query" to "the time left on the timer", "timer_cancel" to "cancelling the timer",
        "calendar_query" to "your appointments", "calendar_create" to "creating an appointment", "day_overview" to "your day overview", "tasks_create" to "creating a task",
        "tasks_list" to "your tasks", "school_timetable" to "your timetable", "school_next_lesson" to "your next lesson", "school_room" to "your room",
        "school_exams" to "your exams", "school_homework" to "your homework", "school_cancelled" to "cancelled lessons", "school_messages" to "school messages",
        "anime_airing" to "anime today", "anime_next" to "your next anime episode", "anime_behind" to "anime you are behind on", "anime_title" to "an anime", "anime_progress" to "recording anime progress", "anime_status" to "changing an anime status", "anime_refresh" to "refreshing the anime tracker", "anime_changes" to "moved anime episodes",
        "music_play" to "playing music", "music_pause" to "pausing the music", "music_next" to "the next song", "music_previous" to "the previous song", "song_recognize" to "recognising a song",
        "lyrics" to "song lyrics", "call" to "calling someone", "navigation" to "navigation", "open_app" to "opening an app", "search_web" to "a web search", "translate" to "a translation",
        "calculator" to "a calculation", "battery" to "the battery level", "flashlight_on" to "turning the flashlight on", "flashlight_off" to "turning the flashlight off",
        "system_settings" to "changing a setting", "memory_remember" to "remembering something", "memory_recall" to "asking your memory", "joke" to "a joke", "smalltalk" to "a little chat",
        "smalltalk_greeting" to "a greeting", "smalltalk_howareyou" to "how I am", "smalltalk_thanks" to "a thank you", "smalltalk_farewell" to "a goodbye", "smalltalk_identity" to "who I am",
        "smalltalk_help" to "what I can do", "smalltalk_compliment" to "a compliment", "smalltalk_love" to "a declaration of love", "smalltalk_insult" to "an insult", "smalltalk_feeling_bad" to "that you feel bad", "smalltalk_feeling_good" to "that you feel good",
    )
}
