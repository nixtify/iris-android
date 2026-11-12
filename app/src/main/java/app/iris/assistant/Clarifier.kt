package app.iris.assistant

import org.stypox.dicio.iris.nlu.Prediction
import java.time.LocalDate

/** Short, parameter-free interpretations of the current Brain ranking, never generic command presets. */
object Clarifier {
    data class Offer(
        val display: String,
        val label: String,
        /** Keep only values the user actually supplied. */
        val text: String,
        val heads: Map<String, String> = emptyMap(),
        val day: LocalDate = LocalDate.now(),
        val token: String = java.util.UUID.randomUUID().toString(),
    )
    const val MAX = 3
    const val MIN_SHARE = .12f

    /** A tail of unrelated low scores must not become a random recommendation. */
    fun offers(top: List<Prediction>, text: String, de: Boolean, heads: Map<String, String> = emptyMap(), today: LocalDate = LocalDate.now()): List<Offer> {
        val ranked = top.filter { it.probability.isFinite() && it.probability in 0f..1f }
            .sortedByDescending { it.probability }.distinctBy { it.label }
        val eligible = ranked.filter { title(it.label, de) != null }
        val best = eligible.firstOrNull()?.probability ?: return emptyList()
        if (best < MIN_SHARE) return emptyList()
        if (ranked.firstOrNull()?.let { it.label == "none" && it.probability >= .75f } == true) return emptyList()
        val strongestFamily = family(eligible.first().label)
        return eligible.filter {
            it.probability >= maxOf(MIN_SHARE, best * .45f) && best - it.probability <= .25f &&
                (family(it.label) == strongestFamily || (it.probability >= best * .7f && best - it.probability <= .14f))
        }.take(MAX).map { Offer(title(it.label, de)!!, it.label, text, heads.toMap(), today) }
    }

    /** Offer a choice before execution when the two strongest functions are genuinely close. */
    fun ambiguous(top: List<Prediction>): Boolean {
        val p = top.filter { title(it.label, true) != null && it.probability.isFinite() }.sortedByDescending { it.probability }
        return p.size > 1 && p[0].probability < .85f && p[1].probability >= .22f && p[0].probability - p[1].probability <= .18f
    }

    private fun family(label: String): String = when {
        label.startsWith("school_") -> "school"
        label.startsWith("alarm_") || label.startsWith("timer_") || label in setOf("time", "date") -> "clock"
        label.startsWith("music_") || label in setOf("lyrics", "song_recognize") -> "music"
        label.startsWith("anime_") -> "anime"
        label.startsWith("calendar_") -> "calendar"
        else -> label
    }

    /** A chosen intent keeps explicit parameters, never a parser's full-utterance fallback as a contact/app/fact. */
    fun frame(offer: Offer): org.stypox.dicio.iris.dialog.Frame {
        val frame = org.stypox.dicio.iris.dialog.FrameBuilder.build(offer.label, offer.text, offer.day, offer.heads)
        val slot = org.stypox.dicio.iris.dialog.FrameBuilder.primarySlot(offer.label)
        val clean = org.stypox.dicio.iris.nlu.NetCommands.clean(offer.text)
        return if (offer.label in setOf("call", "navigation", "open_app", "memory_remember", "tasks_create") && slot != null && frame.slots[slot] == clean)
            frame.copy(slots = frame.slots - slot) else frame
    }

    /** A short name of a function as a heading: "Raum", "Timer stellen". Null: nothing to offer for it. */
    fun title(label: String, de: Boolean): String? = (if (de) DE else EN)[label]

    private val DE = mapOf(
        "weather" to "Wetter", "time" to "Uhrzeit", "date" to "Datum", "alarm_set" to "Wecker stellen …", "alarm_next" to "Nächster Wecker", "alarm_list" to "Meine Wecker",
        "timer_set" to "Timer stellen …", "timer_query" to "Restzeit des Timers", "timer_cancel" to "Timer beenden",
        "calendar_query" to "Termine", "calendar_create" to "Termin anlegen …", "day_overview" to "Tagesübersicht", "tasks_create" to "Aufgabe anlegen", "tasks_list" to "Aufgaben",
        "school_timetable" to "Stundenplan", "school_next_lesson" to "Nächste Stunde", "school_room" to "Raum", "school_exams" to "Klausuren", "school_homework" to "Hausaufgaben",
        "school_cancelled" to "Ausfälle", "school_messages" to "Schulnachrichten",
        "anime_airing" to "Anime-Folgen", "anime_next" to "Nächste Anime-Folge", "anime_behind" to "Anime im Rückstand", "anime_title" to "Anime suchen", "anime_progress" to "Anime-Fortschritt eintragen",
        "anime_status" to "Anime-Status ändern", "anime_refresh" to "Anime-Tracker aktualisieren", "anime_changes" to "Verschobene Anime-Folgen",
        "music_play" to "Musik abspielen", "music_pause" to "Musik pausieren", "music_next" to "Nächstes Lied", "music_previous" to "Vorheriges Lied", "song_recognize" to "Lied erkennen",
        "lyrics" to "Liedtext", "call" to "Anrufen …", "navigation" to "Navigation starten", "open_app" to "App öffnen …", "search_web" to "Im Web suchen", "translate" to "Übersetzen",
        "calculator" to "Ausrechnen", "battery" to "Akkustand", "flashlight_on" to "Taschenlampe an", "flashlight_off" to "Taschenlampe aus",
        "system_settings" to "Einstellung ändern", "memory_remember" to "Merken", "memory_recall" to "Gemerktes abrufen", "joke" to "Witz erzählen",
    )
    private val EN = mapOf(
        "weather" to "Weather", "time" to "Time", "date" to "Date", "alarm_set" to "Set an alarm …", "alarm_next" to "Next alarm", "alarm_list" to "My alarms",
        "timer_set" to "Set a timer …", "timer_query" to "Time left on the timer", "timer_cancel" to "Stop the timer",
        "calendar_query" to "Appointments", "calendar_create" to "Create an appointment …", "day_overview" to "Day overview", "tasks_create" to "Create a task", "tasks_list" to "Tasks",
        "school_timetable" to "Timetable", "school_next_lesson" to "Next lesson", "school_room" to "Room", "school_exams" to "Exams", "school_homework" to "Homework",
        "school_cancelled" to "Cancelled lessons", "school_messages" to "School messages",
        "anime_airing" to "Anime episodes", "anime_next" to "Next anime episode", "anime_behind" to "Anime I am behind on", "anime_title" to "Look up an anime", "anime_progress" to "Record anime progress",
        "anime_status" to "Change an anime status", "anime_refresh" to "Refresh the anime tracker", "anime_changes" to "Moved anime episodes",
        "music_play" to "Play music", "music_pause" to "Pause the music", "music_next" to "Next song", "music_previous" to "Previous song", "song_recognize" to "Recognise a song",
        "lyrics" to "Song lyrics", "call" to "Call", "navigation" to "Start navigation", "open_app" to "Open an app", "search_web" to "Search the web", "translate" to "Translate",
        "calculator" to "Calculate", "battery" to "Battery level", "flashlight_on" to "Flashlight on", "flashlight_off" to "Flashlight off",
        "system_settings" to "Change a setting", "memory_remember" to "Remember this", "memory_recall" to "Recall a memory", "joke" to "Tell a joke",
    )
}
