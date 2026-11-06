package org.stypox.dicio.iris.dialog

/**
 * The general dialogue architecture in one table. Every function (network label) declares which kinds of follow-up it supports; the generic
 * mechanisms in this package (Ellipsis, Carry, Toggle, PickTalk, ListTalk, Again) read these specs, so a new function gets context by adding one line here,
 * not by writing special cases. A unit test checks that every label of the network has a spec and that the declarations are consistent.
 */
enum class Follow {
    /** "again / nochmal": run the last request once more with fresh data. */
    AGAIN,
    /** "no, I meant Tuesday / Tom": replace a detail of the last request. */
    CORRECT,
    /** "and tomorrow? / in Munich?": same function, changed details. */
    ELLIPSIS,
    /** "and off again": the opposite of the last switch. */
    INVERSE,
    /** "the second one / the Arbeit number": choose from options just offered. */
    PICK,
    /** "which room? / who teaches that? / due when?": ask about a shown item. */
    ATTRIBUTE,
    /** "and after that? / before that / the third / the last / and maths?": move around in a shown list. */
    NAVIGATE,
    /** "call him / the lyrics for it / navigate there": a pronoun is filled from the conversation. */
    PRONOUN,
    /** "what is on then?": a date or place word points back to the turn before. */
    CARRY,
    /** "another one": more of the same (jokes, songs). Same as AGAIN with fresh content. */
    MORE,
}

data class FeatureSpec(val label: String, val follows: Set<Follow>, val inverse: String? = null, val lists: String? = null, val limit: String = "")

object FeatureSpecs {
    private val base = setOf(Follow.AGAIN)
    private val slots = base + setOf(Follow.CORRECT, Follow.ELLIPSIS, Follow.CARRY)
    private val listed = slots + setOf(Follow.ATTRIBUTE, Follow.NAVIGATE)

    private fun s(label: String, follows: Set<Follow>, inverse: String? = null, lists: String? = null, limit: String = "") = label to FeatureSpec(label, follows, inverse, lists, limit)

    val all: Map<String, FeatureSpec> = mapOf(
        s("weather", slots + Follow.ATTRIBUTE, lists = "weather", limit = ""),
        s("time", base), s("date", base),
        s("alarm_set", slots), s("alarm_next", slots), s("alarm_list", slots),
        s("timer_set", slots + Follow.MORE, limit = "Android cannot read, change or cancel running timers"),
        s("timer_query", base, limit = "Android cannot read running timers"), s("timer_cancel", base, limit = "Android cannot cancel timers"),
        s("calendar_query", listed, lists = "event"), s("calendar_create", slots), s("day_overview", slots),
        s("tasks_create", base + setOf(Follow.CORRECT, Follow.CARRY)), s("tasks_list", base + setOf(Follow.ELLIPSIS, Follow.ATTRIBUTE, Follow.NAVIGATE), lists = "task"),
        s("school_timetable", listed, lists = "lesson"), s("school_next_lesson", listed, lists = "lesson"), s("school_room", listed, lists = "lesson"),
        s("school_exams", listed, lists = "exam"), s("school_homework", listed, lists = "homework"),
        s("school_cancelled", slots), s("school_messages", base),
        s("anime_airing", listed, lists = "anime"), s("anime_next", base + setOf(Follow.ATTRIBUTE, Follow.NAVIGATE), lists = "anime"),
        s("anime_behind", base + setOf(Follow.ATTRIBUTE, Follow.NAVIGATE, Follow.PICK), lists = "anime"), s("anime_title", base + setOf(Follow.CORRECT, Follow.PRONOUN, Follow.ATTRIBUTE)),
        s("anime_progress", base + setOf(Follow.CORRECT, Follow.PICK, Follow.PRONOUN)), s("anime_status", base + setOf(Follow.CORRECT, Follow.PICK, Follow.PRONOUN)),
        s("anime_refresh", base), s("anime_changes", base + Follow.NAVIGATE, lists = "anime"),
        s("music_play", base + setOf(Follow.INVERSE, Follow.MORE), inverse = "music_pause"), s("music_pause", base + Follow.INVERSE, inverse = "music_play"),
        s("music_next", base + Follow.MORE), s("music_previous", base),
        s("song_recognize", base + Follow.MORE), s("lyrics", base + setOf(Follow.CORRECT, Follow.PRONOUN)),
        s("call", base + setOf(Follow.CORRECT, Follow.PICK, Follow.PRONOUN), lists = "contact"), s("navigation", base + setOf(Follow.CORRECT, Follow.PRONOUN)),
        s("open_app", base + setOf(Follow.CORRECT, Follow.PRONOUN)), s("search_web", base + Follow.CORRECT), s("translate", base + Follow.CORRECT),
        s("calculator", base), s("battery", base),
        s("flashlight_on", base + Follow.INVERSE, inverse = "flashlight_off"), s("flashlight_off", base + Follow.INVERSE, inverse = "flashlight_on"),
        s("system_settings", base + Follow.CORRECT, limit = "Android only lets Iris open the settings panel, not switch Wi-Fi or Bluetooth itself"),
        s("memory_remember", base + Follow.CORRECT), s("memory_recall", base),
        s("joke", base + Follow.MORE), s("smalltalk", base),
        s("smalltalk_greeting", base), s("smalltalk_howareyou", base), s("smalltalk_thanks", base), s("smalltalk_farewell", base), s("smalltalk_identity", base),
        s("smalltalk_help", base), s("smalltalk_compliment", base), s("smalltalk_love", base), s("smalltalk_insult", base), s("smalltalk_feeling_bad", base), s("smalltalk_feeling_good", base),
        s("none", emptySet()),
    )

    fun of(label: String): FeatureSpec? = all[label]
}
