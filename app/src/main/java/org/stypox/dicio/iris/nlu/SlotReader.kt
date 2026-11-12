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
        // The past is only meaningful for reading (calendar, timetable, anime history); an alarm, a weather forecast or a new appointment cannot lie in it.
        val pastNotAllowed = label in setOf("weather", "alarm_set", "timer_set", "calendar_create") && date.slot?.date?.isBefore(today) == true
        val timeProblem = when { date.invalid || pastNotAllowed -> Clarification.INVALID_DATE; time.ambiguous -> Clarification.TIME; time.invalid -> Clarification.INVALID_TIME; else -> null }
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

    private val callLead = Regex("(?iu)^(?:ruf|rufe|wähl|wähle|telefoniere mit|stell mich zu|verbinde mich mit|hol|call|phone|ring up|ring|dial|get|connect me (?:with|to)|patch me through to|put a call through to|give)\\s+(?:(?:mir|me|bitte|please)\\s+)*(?:(?:the|my|meine[nrm]?|meinen|mein)\\s+)?")
    private val callTail = Regex("(?iu)\\s+(?:an|ans telefon|durch|on the phone|a ring|a call|now|jetzt|bitte|please)$")
    /** The person or number to call, or null when only a verb was said. */
    fun callTarget(input: String): String? {
        val clean = NetCommands.clean(input)
        if (Regex("(?iu)^(?:ruf|rufe|anruf|call|phone|ring|dial|telefon)(?:\\s+(?:an|mal|bitte|please|now|jetzt))*$").matches(clean)) return null
        var t = clean.replace(callLead, "")
        repeat(3) { t = t.replace(callTail, "") }
        return t.trim().takeIf { it.length >= 2 }
    }

    private val navLead = Regex("(?iu)^(?:navigier(?:e)?(?: mich)?|navigate(?: me)?|take me|bring mich|führe mich|fahr mich|route|directions?|how do i get|wie komme ich|show me the way)\\s*")
    fun destination(input: String): String? {
        val t = NetCommands.clean(input)
        Regex("(?iu)\\b(?:to|zu|zum|zur|nach|towards)\\s+(.{2,100})$").find(t)?.let { return it.groupValues[1].trim() }
        return t.replace(navLead, "").trim().takeIf { it.length >= 2 }
    }

    private val appLead = Regex("(?iu)(?:open|launch|start|search up|look up|go to|bring up|bring me to|get me to|öffne|oeffne|starte|mach|geh zu|ich (?:will|möchte)|i want(?: to (?:use|watch|open))?|i'd like|give me)\\s+(?:the\\s+|die\\s+|den\\s+|das\\s+|my\\s+|meine\\s+)?(?:app\\s+)?(.+)$")
    fun appName(input: String): String { val t = NetCommands.clean(input); return appLead.find(t)?.groupValues?.get(1)?.trim() ?: t }

    private val searchLead = Regex("(?iu)(?:search(?: up| for)?|google|look up|find|such(?:e)?(?: nach)?|schau(?: nach)?)\\s+(?:for\\s+|nach\\s+)?(.+)$")
    fun searchQuery(input: String): String { val t = NetCommands.clean(input); return searchLead.find(t)?.groupValues?.get(1)?.trim() ?: t }

    private val factLead = Regex("(?iu)^(?:merk dir|merke dir|merk|remember|notier(?:e)?|schreib auf|keep in mind|denk daran|denk dran|note)\\s*(?:dass|that|bitte|please)?\\s*")
    fun fact(input: String): String? = NetCommands.clean(input).replace(factLead, "").trim().takeIf { it.length >= 2 }

    private val taskLead = Regex("(?iu)^(?:bitte\\s+|please\\s+)?(?:erstelle|erstell|füge|lege|leg|trag|schreib|notiere|speichere?|add|create|new|neue|make|put)\\s+(?:mir\\s+|me\\s+)?(?:(?:eine|1|a|an)\\s+)?(?:neue\\s+|new\\s+)?(?:aufgabe|task|to[ -]?do)?\\s*(?:(?:für mich|for me|for myself)\\s+)?(?:namens\\s+|called\\s+|named\\s+|mit dem titel\\s+|für\\s+|for\\s+|about\\s+|saying\\s+|that says\\s+|to\\s+|:)?\\s*(?:(?:für mich|for me)\\s+)?")
    fun taskTitle(input: String): String? = NetCommands.clean(input).replace(taskLead, "").trim().trimStart('.', ':', ',', ' ')
        .takeIf { it.length >= 2 && !it.equals("task", true) && !it.equals("aufgabe", true) && !it.matches(Regex("(?i)to[ -]?do")) }

    private val generic = Regex("(?iu)^(?:music|musik|something|etwas|was|again|weiter|on|it|das|the music|die musik|the song|das lied|where i stopped|where it stopped|from before)\\b.*$|.*\\b(?:where (?:i|it) (?:stopped|paused|left off)|wo ich aufgehört|aufgehört habe|von vorhin)\\b.*")
    /** "play some jazz" -> "some jazz"; null for "continue the music". */
    fun musicQuery(input: String): String? {
        val q = Regex("(?iu)^(?:play|spiel(?:e)?|put on|start|mach|setz)\\s+(.+)$").find(NetCommands.clean(input))?.groupValues?.get(1)?.trim() ?: return null
        return q.takeIf { it.length >= 2 && !generic.matches(it) }
    }

    fun wantsTomorrow(input: String): Boolean = nluRegex("\\b(?:morgen|tomorrow|tomorrow'?s|morgige|morgigen)\\b").containsMatchIn(Normalizer.normalize(input))
}
