package org.stypox.dicio.iris.nlu

/**
 * Beta "network only" mode: the small intent model decides WHAT was asked, and this file turns that decision into a sentence
 * the existing functions (weather, Untis, timers, ...) can run. The old keyword routing therefore no longer decides anything;
 * it only executes. Where a function needs details (a place, a time, a name), the original sentence is kept so the usual
 * extractors can still read them.
 */
object NetCommands {
    private fun has(text: String, pattern: String) = Regex("(?iu)\\b(?:$pattern)").containsMatchIn(text)
    /** The sentence as it is if it already carries the function's keyword, otherwise with [prefix] in front. */
    private fun ensure(text: String, keywords: String, prefix: String) = if (has(text, keywords)) text else prefix + text

    /** A sentence the existing functions understand for [label], or null when nothing can be run for it (label "none"). */
    fun canonical(label: String, text: String): String? {
        val t = text.trim()
        return when (label) {
            "weather" -> ensure(t, "wetter|weather|regn|rain|schirm|umbrella|jacke|jacket|schnee|snow|kalt|cold|warm|sonn|sun|wind|gewitter|storm|temperatur|grad|forecast|vorhersage", "weather ")
            "time" -> "what time is it"
            "date" -> "what day is it"
            "alarm_set" -> ensure(t, "wecker|alarm|wake|weck", "set alarm ")
            "alarm_next" -> "when is my next alarm"
            "alarm_list" -> "which alarms do i have"
            "timer_set" -> ensure(t, "timer|countdown", "timer ")
            "timer_query" -> "how long is left on the timer"
            "timer_cancel" -> "cancel the timer"
            "calendar_query", "day_overview" -> if (label == "day_overview") "what is on my calendar today" else ensure(t, "termin|kalender|calendar|appointment|schedule|event|meeting|plan", "calendar ")
            "calendar_create" -> {
                val keyed = ensure(t, "termin|kalender|calendar|appointment|event|meeting", "calendar ")
                if (has(t, "trag|trage|erstell|erstelle|füge|fuege|add|create|schedule an|book|plane|speichere|save|enter|make|put|buche")) keyed else "add $keyed"
            }
            "school_timetable" -> ensure(t, "stundenplan|timetable|time table|schedule|unterricht|stunden|lessons|classes|schule|school|fächer|subjects|schultag", "timetable ")
            "school_next_lesson" -> if (has(t, "jetzt|gerade|aktuell|now|current|currently")) "current lesson" else "next lesson"
            "school_room" -> if (has(t, "jetzt|gerade|aktuell|now|current|currently")) "which room is my current lesson in" else "which room is my next lesson in"
            "school_exams" -> if (has(t, "nächst|next")) "next exam" else "exams"
            "school_cancelled" -> "which lessons are cancelled"
            "school_homework" -> ensure(t, "hausaufgabe|hausis|homework|aufgeben|auf haben", "homework ")
            "school_messages" -> "school messages"
            "flashlight_on" -> "flashlight on"
            "flashlight_off" -> "flashlight off"
            "battery" -> "battery level"
            "call" -> ensure(t, "call|ruf|anruf|telefon|wähl|waehl|phone|ring|dial", "call ")
            "navigation" -> ensure(t, "navigi|navigat|route|direction|wie komme ich|how do i get|bring mich|take me|weg zu|führe|guide", "navigate to ")
            "song_recognize" -> "what song is this"
            "lyrics" -> ensure(t, "lyrics|liedtext|songtext|text", "lyrics ")
            "translate" -> ensure(t, "übersetz|translate|auf englisch|auf deutsch|auf französisch|auf spanisch|auf italienisch|in english|in german|in french|in spanish|in italian|heißt|bedeutet|how do you say|wie sagt", "translate ")
            "music_play" -> "resume music"
            "music_pause" -> "pause music"
            "music_next" -> "next song"
            "music_previous" -> "previous song"
            "open_app" -> ensure(t, "öffne|oeffne|starte|open|launch|start|mach|go to|bring", "open ")
            "search_web" -> ensure(t, "such|search|google|bing|duckduckgo|look up|find|schau", "search for ")
            "calculator", "system_settings", "smalltalk" -> t
            "tasks_list" -> ensure(t, "aufgaben|tasks|to[ -]?do", "tasks ")
            "tasks_create" -> {
                app.iris.skills.ReminderTask.title(t)?.let { return "remind me to $it" } // Filen fork: reminders ask for a time first
                val title = t.replace(Regex("(?iu)^(?:bitte\\s+|please\\s+)?(?:erstelle|erstell|füge|lege|leg|trag|schreib|notiere|speichere?|add|create|new|neue|make|put|erinnere mich an|remind me to)\\s+(?:mir\\s+|me\\s+)?(?:(?:eine|1|a|an)\\s+)?(?:neue\\s+|new\\s+)?(?:aufgabe|task|to[ -]?do)?\\s*(?:namens\\s+|called\\s+|named\\s+|mit dem titel\\s+|für\\s+|to\\s+|:)?\\s*"), "").trim().trimStart('.', ':', ',', ' ').trimEnd('.', '!')
                if (title.length >= 2 && !title.equals("task", true) && !title.equals("aufgabe", true) && !title.matches(Regex("(?i)to[ -]?do"))) "add a task $title" else null
            }
            "anime_airing" -> ensure(t, "anime|animes|serie|serien|folge|folgen|episode|episodes|show|shows", "anime ")
            "anime_next" -> "what is my next anime"
            "anime_behind" -> "which anime am i behind on"
            "anime_title" -> ensure(t, "anime", "anime ")
            "joke" -> "tell me a joke"
            "memory_remember" -> ensure(t, "merk|remember|notier|vergiss|denk dran|note|keep in mind|schreib auf|speichere", "remember that ")
            "memory_recall" -> "what do you know about me"
            else -> null // "none" and anything unknown
        }
    }
}
