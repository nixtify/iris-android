package org.stypox.dicio.iris.nlu

import java.time.LocalDate

/**
 * Net-first chain, step 2: the network has decided WHAT was asked (a label); this reads the DETAILS (date, time, duration, place,
 * name) from the sentence and returns a typed [RoutedIntent] that the functions run directly. The reading is the Rust core's
 * (`iris_nlu::slots`); the mappings to the app's own types stay here.
 */
object SlotReader {
    /** The functions that already run on typed requests. */
    val typedLabels = setOf("weather", "time", "date", "alarm_set", "alarm_next", "alarm_list", "timer_set", "timer_query", "timer_cancel", "calendar_query", "calendar_create")

    /** The details of a typed request (the core's `iris_nlu::slots::routed`). */
    fun routed(label: String, input: String, today: LocalDate = LocalDate.now()): RoutedIntent? =
        if (label !in typedLabels) null else NluCore.routed(uniffi.iris_ffi.nluRouted(label, input, today.toString()))

    /** "flashlight_on" / "flashlight_off" need no details at all. */
    fun flashlight(label: String): Boolean? = when (label) { "flashlight_on" -> true; "flashlight_off" -> false; else -> null }

    // --- details for the other functions -------------------------------------------------------------------------------

    fun untisView(label: String): org.stypox.dicio.iris.untis.UntisView? = when (label) {
        "school_timetable" -> org.stypox.dicio.iris.untis.UntisView.TIMETABLE
        "school_next_lesson" -> org.stypox.dicio.iris.untis.UntisView.NEXT_LESSON
        "school_room" -> org.stypox.dicio.iris.untis.UntisView.ROOM
        "school_exams" -> org.stypox.dicio.iris.untis.UntisView.EXAMS
        "school_homework" -> org.stypox.dicio.iris.untis.UntisView.HOMEWORK
        "school_cancelled" -> org.stypox.dicio.iris.untis.UntisView.CANCELLED
        "school_messages" -> org.stypox.dicio.iris.untis.UntisView.MESSAGES
        else -> null
    }

    /** The person or number to call, or null when only a verb was said. */
    fun callTarget(input: String): String? = uniffi.iris_ffi.nluCallTarget(input)
    fun destination(input: String): String? = uniffi.iris_ffi.nluDestination(input)
    fun appName(input: String): String = uniffi.iris_ffi.nluAppName(input)
    fun searchQuery(input: String): String = uniffi.iris_ffi.nluSearchQuery(input)
    fun fact(input: String): String? = uniffi.iris_ffi.nluFact(input)
    fun taskTitle(input: String): String? = uniffi.iris_ffi.nluTaskTitle(input)
    /** "play some jazz" -> "some jazz"; null for "continue the music". */
    fun musicQuery(input: String): String? = uniffi.iris_ffi.nluMusicQuery(input)
    fun wantsTomorrow(input: String): Boolean = uniffi.iris_ffi.nluWantsTomorrow(input)
}
