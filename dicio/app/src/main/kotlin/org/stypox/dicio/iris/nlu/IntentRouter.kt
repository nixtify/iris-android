package org.stypox.dicio.iris.nlu

import java.time.LocalDate
import java.time.LocalTime
import java.time.Duration

enum class IntentKind { WEATHER, ALARM_SET, ALARM_NEXT, ALARM_LIST, TIMER_SET, TIMER_QUERY, TIMER_CANCEL, CALENDAR_QUERY, CALENDAR_CREATE, TIME, DATE }
enum class WeatherAdvice { JACKET, UMBRELLA }
enum class Clarification { PLACE, PLACE_UNCLEAR, TIME, DURATION, INVALID_TIME, INVALID_DATE }
data class RoutedIntent(val kind: IntentKind, val date: DateSlot? = null, val place: String? = null,
    val time: LocalTime? = null, val duration: Duration? = null, val clarification: Clarification? = null, val advice: Set<WeatherAdvice> = emptySet(), val timerName: String? = null)

/** Pure, bounded rule routing. Unknown commands are deliberately left to Dicio. */
object IntentRouter {
    fun followUp(previous: RoutedIntent, input: String, language: String, today: LocalDate = LocalDate.now()): RoutedIntent? {
        route(input, language, today)?.let { return it }
        if (org.stypox.dicio.iris.actions.ExtraCommandParser.parse(input,language) != null) return null
        val t = Normalizer.normalize(input)
        return when (previous.clarification) {
            Clarification.PLACE, Clarification.PLACE_UNCLEAR -> if (org.stypox.dicio.iris.dialogue.DialogReply.confirmation(input) != null) null
                else PlaceExtractor.extract("wetter in $t")?.let { previous.copy(place = it, clarification = null) }
            Clarification.TIME, Clarification.INVALID_TIME -> {
                val time = TimeExtractor.extract(if (t.matches(nluRegex("\\d{1,2}"))) "um $t" else t)
                if (time.time != null && !time.invalid && !time.ambiguous) previous.copy(time = time.time, clarification = null) else null
            }
            Clarification.DURATION -> DurationExtractor.extract(t)?.let { previous.copy(duration = it, clarification = null) }
            Clarification.INVALID_DATE -> null
            null -> null
        }
    }
    fun route(input: String, language: String, today: LocalDate = LocalDate.now()): RoutedIntent? {
        if (language !in setOf("de", "en")) return null
        val marker = Regex("(?i)\\b(?:mit(?: dem)? (?:namen|titel)|namens|called|named|titled|with(?: the)? title)\\s+(.+)$").find(input)
        val prefix = marker?.let { input.substring(0,it.range.first) }
        val namedPayload = prefix?.takeIf { Regex("(?i)\\b(?:timer|timers|termin|termine|kalender|calendar|appointment|appointments)\\b").containsMatchIn(it) }
        val t = Normalizer.normalize(namedPayload ?: input)
        if (nluRegex("^(?:öffne|starte|open|launch|suche|search)\\b").containsMatchIn(t)) return null
        val date = DateExtractor.extract(t, today)
        val time = TimeExtractor.extract(date.rest)
        val duration = DurationExtractor.extract(date.rest)
        fun has(pattern: String) = nluRegex(pattern).containsMatchIn(t)
        if (has("\\b(wetter|weather|regnet|regnen|rain|raining|schirm|umbrella|jacke|jacket)\\b")) {
            val location = PlaceExtractor.resolve(time.rest)
            val place = location.place
            return RoutedIntent(IntentKind.WEATHER, date.slot ?: DateSlot(today, if (time.time != null) Period.DAY else Period.NOW), place, time = time.time, clarification = if (date.invalid) Clarification.INVALID_DATE else if (time.ambiguous) Clarification.TIME else if (time.invalid) Clarification.INVALID_TIME else if (location.needsClarification) Clarification.PLACE_UNCLEAR else if (place == null) Clarification.PLACE else null, advice = buildSet {
                if (has("\\b(jacke|jacket)\\b")) add(WeatherAdvice.JACKET)
                if (has("\\b(schirm|umbrella)\\b")) add(WeatherAdvice.UMBRELLA)
            })
        }
        if (has("\\b(wecker|weck mich|alarm|alarms|wake me|aufstehen|get up|geweckt|woken up)\\b")) {
            if (has("\\b(welche|welchen|alle|welcher|which|all|show|what alarms)\\b") && !has("\\b(wann|when|next|nächste|nächster)\\b")) return RoutedIntent(IntentKind.ALARM_LIST,date.slot)
            if (has("\\b(wann|when|nächster|nächsten|next|what time|wie spät)\\b")) return RoutedIntent(IntentKind.ALARM_NEXT, date.slot)
            return RoutedIntent(IntentKind.ALARM_SET, date.slot, time = time.time, clarification = when { date.invalid -> Clarification.INVALID_DATE; time.ambiguous -> Clarification.TIME; time.invalid -> Clarification.INVALID_TIME; time.time == null -> Clarification.TIME; else -> null })
        }
        if (has("\\b(?:timer|timers)\\b")) {
            val timerName = marker?.groupValues?.get(1)?.trim()?.takeIf { it.length in 1..80 }
            if (has("\\b(stoppe|stop|cancel|lösche|beende)\\b")) return RoutedIntent(IntentKind.TIMER_CANCEL,timerName=timerName)
            if (has("\\b(wie lange|how long|remaining|noch|welche|welcher|welchen|which|what|all|laufen|active|running)\\b")) return RoutedIntent(IntentKind.TIMER_QUERY,timerName=timerName)
            if (time.time != null) return RoutedIntent(IntentKind.ALARM_SET, date.slot, time = time.time)
            return RoutedIntent(IntentKind.TIMER_SET, duration = duration, clarification = if (duration == null) Clarification.DURATION else null,timerName=timerName)
        }
        if (has("\\b(termin|termine|kalender|calendar|appointment|appointments|schedule|habe ich.*zeit|do i have.*(?:anything|time))\\b")) {
            val create = has("\\b(trag|trage|erstell|erstelle|add|create|schedule an|book)\\b")
            return RoutedIntent(if (create) IntentKind.CALENDAR_CREATE else IntentKind.CALENDAR_QUERY, date.slot ?: DateSlot(today), time = time.time)
        }
        if (has("\\b(wie spät|wie viel uhr|what time)\\b")) return RoutedIntent(IntentKind.TIME)
        if (has("\\b(welcher tag|welches datum|what day|what's the date|what is the date)\\b")) return RoutedIntent(IntentKind.DATE, DateSlot(today))
        return null
    }
}
