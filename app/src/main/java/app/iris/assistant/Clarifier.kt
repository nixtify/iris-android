package app.iris.assistant

import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.Prediction
import java.time.LocalDate

/**
 * When the network is not sure what was meant, Iris offers up to three readings of the sentence to tap. They come from
 * the network's own nearest guesses for THIS sentence, never from a fixed list. A guess that depends on a day and was
 * said without one is spread over today and tomorrow, so the offer names the whole request ("Room for tomorrow").
 */
object Clarifier {
    /** One reading: what the cloud shows, the function it runs, and the sentence the values are read from. */
    /** [dayAdded]: the day in [text] was put there by the offer, not said. */
    data class Offer(val display: String, val label: String, val text: String, val dayAdded: Boolean = false)

    const val MAX = 3
    /** A guess below this share is not close to what was said. */
    const val NEAR = 0.07f
    /** After a function has already run, only a strong runner-up is worth a cloud. */
    const val NEAR_AFTER_RUN = 0.15f

    private val dayable = setOf("weather", "calendar_query", "day_overview", "school_timetable", "school_room", "school_cancelled", "school_homework", "school_exams", "anime_airing", "tasks_list")

    /**
     * [top] is the network's ranking for [text]. [skip] is a function that was already run (then the offers are the
     * alternatives to it).
     */
    fun offers(top: List<Prediction>, text: String, de: Boolean, skip: String? = null, today: LocalDate = LocalDate.now(), near: Float = if (skip == null) NEAR else NEAR_AFTER_RUN): List<Offer> {
        val close = top.filter { it.label != "none" && it.label != skip && !it.label.startsWith("op_") && !it.label.startsWith("smalltalk") && it.probability >= near && title(it.label, de) != null }
            .distinctBy { it.label }.take(MAX)
        if (close.isEmpty()) return emptyList()
        val hasDay = DateExtractor.extract(Normalizer.normalize(text), today).slot != null
        val out = ArrayList<Offer>()
        fun plain(label: String) = Offer(title(label, de)!!, label, text)
        fun onDay(label: String, tomorrow: Boolean) = Offer(
            title(label, de)!! + if (de) (if (tomorrow) " für morgen" else " für heute") else (if (tomorrow) " for tomorrow" else " for today"),
            label, text.trim().trimEnd('.', '!', '?') + if (de) (if (tomorrow) " morgen" else " heute") else (if (tomorrow) " tomorrow" else " today"),
            dayAdded = true,
        )
        // With room to spare, the nearest day-bound guess is offered for both days; the other guesses follow as they are.
        val spread = close.firstOrNull { it.label in dayable }?.label?.takeIf { !hasDay && close.size < MAX }
        for (p in close) {
            if (p.label == spread) { out += onDay(p.label, tomorrow = false); out += onDay(p.label, tomorrow = true) }
            else out += plain(p.label)
        }
        return out.distinctBy { it.display }.take(MAX)
    }

    /** A short name of a function as a heading: "Raum", "Timer stellen". Null: nothing to offer for it. */
    fun title(label: String, de: Boolean): String? = (if (de) DE else EN)[label]

    private val DE = mapOf(
        "weather" to "Wetter", "time" to "Uhrzeit", "date" to "Datum", "alarm_set" to "Wecker stellen", "alarm_next" to "Nächster Wecker", "alarm_list" to "Meine Wecker",
        "timer_set" to "Timer stellen", "timer_query" to "Restzeit des Timers", "timer_cancel" to "Timer beenden",
        "calendar_query" to "Termine", "calendar_create" to "Termin anlegen", "day_overview" to "Tagesübersicht", "tasks_create" to "Aufgabe anlegen", "tasks_list" to "Aufgaben",
        "school_timetable" to "Stundenplan", "school_next_lesson" to "Nächste Stunde", "school_room" to "Raum", "school_exams" to "Klausuren", "school_homework" to "Hausaufgaben",
        "school_cancelled" to "Ausfälle", "school_messages" to "Schulnachrichten",
        "anime_airing" to "Anime-Folgen", "anime_next" to "Nächste Anime-Folge", "anime_behind" to "Anime im Rückstand", "anime_title" to "Anime suchen", "anime_progress" to "Anime-Fortschritt eintragen",
        "anime_status" to "Anime-Status ändern", "anime_refresh" to "Anime-Tracker aktualisieren", "anime_changes" to "Verschobene Anime-Folgen",
        "music_play" to "Musik abspielen", "music_pause" to "Musik pausieren", "music_next" to "Nächstes Lied", "music_previous" to "Vorheriges Lied", "song_recognize" to "Lied erkennen",
        "lyrics" to "Liedtext", "call" to "Anrufen", "navigation" to "Navigation starten", "open_app" to "App öffnen", "search_web" to "Im Web suchen", "translate" to "Übersetzen",
        "calculator" to "Ausrechnen", "battery" to "Akkustand", "flashlight_on" to "Taschenlampe an", "flashlight_off" to "Taschenlampe aus",
        "system_settings" to "Einstellung ändern", "memory_remember" to "Merken", "memory_recall" to "Gemerktes abrufen", "joke" to "Witz erzählen",
    )
    private val EN = mapOf(
        "weather" to "Weather", "time" to "Time", "date" to "Date", "alarm_set" to "Set an alarm", "alarm_next" to "Next alarm", "alarm_list" to "My alarms",
        "timer_set" to "Set a timer", "timer_query" to "Time left on the timer", "timer_cancel" to "Stop the timer",
        "calendar_query" to "Appointments", "calendar_create" to "Create an appointment", "day_overview" to "Day overview", "tasks_create" to "Create a task", "tasks_list" to "Tasks",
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
