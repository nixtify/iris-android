package org.stypox.dicio.iris.nlu

import java.time.LocalDate

/**
 * Net-first chain, step 2: the network has decided WHAT was asked (a label); this reads the DETAILS (date, time, duration, place,
 * name) from the sentence and returns a typed [RoutedIntent] that the functions run directly. No keyword decides the function here
 * and no made-up sentence is re-parsed. Labels not handled here return null and still use [NetCommands] (old path).
 */
object SlotReader {
    /** The functions that already run on typed requests. */
    val typedLabels = setOf("weather", "time", "date", "alarm_set", "alarm_next", "alarm_list", "timer_set", "timer_query", "timer_cancel", "calendar_query", "calendar_create")

    fun routed(label: String, input: String, today: LocalDate = LocalDate.now()): RoutedIntent? {
        if (label !in typedLabels) return null
        val cleaned = NetCommands.clean(input).ifBlank { input }
        val marker = Regex("(?i)\\b(?:mit(?: dem)? (?:namen|titel)|namens|called|named|titled|with(?: the)? title)\\s+(.+)$").find(cleaned)
        val t = Normalizer.normalize(if (marker != null && (label.startsWith("timer") || label.startsWith("calendar"))) cleaned.substring(0, marker.range.first) else cleaned)
        val date = DateExtractor.extract(t, today)
        val time = TimeExtractor.extract(date.rest)
        val duration = DurationExtractor.extract(date.rest)
        fun has(pattern: String) = nluRegex(pattern).containsMatchIn(t)
        val timeProblem = when { date.invalid -> Clarification.INVALID_DATE; time.ambiguous -> Clarification.TIME; time.invalid -> Clarification.INVALID_TIME; else -> null }
        return when (label) {
            "weather" -> {
                val location = PlaceExtractor.resolve(time.rest)
                val place = location.place
                RoutedIntent(IntentKind.WEATHER, date.slot ?: DateSlot(today, if (time.time != null) Period.DAY else Period.NOW), place, time = time.time,
                    clarification = timeProblem ?: if (location.needsClarification) Clarification.PLACE_UNCLEAR else if (place == null) Clarification.PLACE else null,
                    advice = buildSet {
                        if (has("\\b(jacke|jacket|mantel|coat)\\b")) add(WeatherAdvice.JACKET)
                        if (has("\\b(schirm|umbrella)\\b")) add(WeatherAdvice.UMBRELLA)
                    })
            }
            "time" -> RoutedIntent(IntentKind.TIME)
            "date" -> RoutedIntent(IntentKind.DATE, DateSlot(today))
            "alarm_set" -> RoutedIntent(IntentKind.ALARM_SET, date.slot, time = time.time, clarification = timeProblem ?: if (time.time == null) Clarification.TIME else null)
            "alarm_next" -> RoutedIntent(IntentKind.ALARM_NEXT, date.slot)
            "alarm_list" -> RoutedIntent(IntentKind.ALARM_LIST, date.slot)
            "timer_set" -> {
                val name = marker?.groupValues?.get(1)?.trim()?.takeIf { it.length in 1..80 }
                RoutedIntent(IntentKind.TIMER_SET, duration = duration, clarification = if (duration == null) Clarification.DURATION else null, timerName = name)
            }
            "timer_query" -> RoutedIntent(IntentKind.TIMER_QUERY)
            "timer_cancel" -> RoutedIntent(IntentKind.TIMER_CANCEL)
            "calendar_query" -> RoutedIntent(IntentKind.CALENDAR_QUERY, date.slot ?: DateSlot(today), time = time.time, clarification = if (date.invalid) Clarification.INVALID_DATE else null)
            "calendar_create" -> RoutedIntent(IntentKind.CALENDAR_CREATE, date.slot ?: DateSlot(today), time = time.time, clarification = if (date.invalid) Clarification.INVALID_DATE else null)
            else -> null
        }
    }

    /** "flashlight_on" / "flashlight_off" need no details at all. */
    fun flashlight(label: String): Boolean? = when (label) { "flashlight_on" -> true; "flashlight_off" -> false; else -> null }
}
