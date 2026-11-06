package app.iris.brain

/**
 * What the conversation looks like at this moment, as the network reads it: the last function, the list on screen with its titles, what Iris is waiting for,
 * and which values are known. [compose] turns it into the short text the network gets in front of the sentence (same as nlu/brain/features.py compose_context).
 */
data class BrainContext(
    val last: String = "", val last2: String = "", val shown: String = "", val titles: List<String> = emptyList(), val focus: Int = -1,
    val has: List<String> = emptyList(), val age: Int = 0, val expect: String = "", val slot: String = "",
) {
    fun isEmpty() = last.isEmpty() && shown.isEmpty() && expect.isEmpty()

    fun compose(): String {
        if (isEmpty() && has.isEmpty()) return "nothing yet"
        val parts = ArrayList<String>()
        if (last.isNotEmpty()) parts.add("last: " + (NICE[last] ?: last.replace('_', ' ')))
        if (last2.isNotEmpty()) parts.add("before: " + (NICE[last2] ?: last2.replace('_', ' ')))
        if (shown.isNotEmpty()) {
            var s = "screen: $shown list" + if (titles.isNotEmpty()) ": " + titles.take(8).joinToString(", ") else ""
            if (focus >= 0) s += "; focus ${focus + 1}"
            parts.add(s)
        }
        if (expect.isNotEmpty()) parts.add("waiting: $expect" + if (slot.isNotEmpty()) " $slot" else "")
        if (has.isNotEmpty()) parts.add("known: " + has.sorted().joinToString(", "))
        if (age >= 1) parts.add("a while ago")
        return if (parts.isEmpty()) "nothing yet" else parts.joinToString("; ")
    }

    companion object {
        val NICE = mapOf(
            "school_next_lesson" to "next lesson", "school_room" to "lesson room", "school_timetable" to "timetable", "school_homework" to "homework", "school_exams" to "exams", "school_cancelled" to "cancelled lessons", "school_messages" to "school messages",
            "weather" to "weather", "calendar_query" to "calendar", "calendar_create" to "new appointment", "day_overview" to "day overview", "anime_airing" to "anime calendar", "anime_next" to "next anime", "anime_behind" to "anime behind",
            "flashlight_on" to "flashlight on", "flashlight_off" to "flashlight off", "music_play" to "music playing", "music_pause" to "music paused", "alarm_set" to "alarm set", "timer_set" to "timer set", "call" to "call", "navigation" to "navigation",
            "lyrics" to "lyrics", "song_recognize" to "song recognised", "tasks_list" to "task list", "tasks_create" to "new task", "joke" to "joke", "time" to "time", "battery" to "battery", "search_web" to "search", "open_app" to "open app",
            "smalltalk_howareyou" to "small talk",
        )

        /** golden.tsv context line: "k=v;k=v" with '|' inside lists. */
        fun parse(line: String): BrainContext {
            val d = line.split(';').filter { it.contains('=') }.associate { it.substringBefore('=') to it.substringAfter('=') }
            return BrainContext(d["last"].orEmpty(), d["last2"].orEmpty(), d["shown"].orEmpty(), d["titles"]?.split('|')?.filter { it.isNotEmpty() }.orEmpty(), d["focus"]?.toIntOrNull() ?: -1,
                d["has"]?.split('|')?.filter { it.isNotEmpty() }.orEmpty(), d["age"]?.toIntOrNull() ?: 0, d["expect"].orEmpty(), d["slot"].orEmpty())
        }
    }
}
