package app.iris.assistant

import com.anisync.android.R

/**
 * The word beside the ring while the phone works on its own ("Homework"): what is being looked at, never a sentence and never a service's
 * name (docs/DESIGN.md, section 4). Only steps the app knows are named. For the model's steps the core has the word (`[steps]` in its
 * modules), and here is the same one.
 */
object Steps {
    /** The word for a function of the Brain ("school_homework"); null shows the ring alone. */
    fun of(name: String): Int? {
        return when {
            name == "school_homework" -> R.string.step_homework
            name == "school_exams" -> R.string.step_exams
            name == "school_messages" -> R.string.step_school_messages
            name.startsWith("school_") -> R.string.step_timetable
            name.startsWith("weather") -> R.string.step_weather
            name == "day_overview" -> R.string.step_day
            name.startsWith("calendar_") -> R.string.step_calendar
            name.startsWith("task_") || name.startsWith("tasks_") -> R.string.step_tasks
            name.startsWith("anime_") -> R.string.step_anime
            name.startsWith("research_") -> R.string.step_research
            name.startsWith("lyrics") -> R.string.step_lyrics
            name == "song_recognize" -> R.string.step_song
            name.startsWith("navigation") -> R.string.step_route
            name == "translate" -> R.string.step_translation
            else -> null
        }
    }
}
