package org.stypox.dicio.iris.dialogue

import java.time.LocalDate
import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.DateExtractor
import org.stypox.dicio.iris.nlu.IntentKind
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.nlu.WeatherAdvice
import org.stypox.dicio.iris.nlu.nluRegex

/**
 * A short sentence that only makes sense after a weather question ("und morgen?", "regnet es dort auch?", "wie sieht es
 * morgen aus?"). Pure; the caller supplies the place from its memory and only asks this while the weather topic is fresh.
 */
object ContextFollowUp {
    private val otherDomain = nluRegex("\\b(?:termin|termine|kalender|calendar|stundenplan|unterricht|schule|school|timetable|wecker|alarm|timer|anime|lied|song|musik|music|aufgabe|task|erinner|remind|ruf|call)\\b")
    private val weatherCue = nluRegex("\\b(?:regnet|regnen|regen|rain|raining|schirm|umbrella|jacke|jacket|kalt|warm|heiß|heiss|windig|wind|sonnig|sonne|schnee|schneit|gewitter|temperatur|grad|cold|hot|sunny|snow|storm|temperature)\\b")
    private val continuation = nluRegex("^(?:und|and|aber|but|auch|also|dort|da|dann|there|wie sieht|wie ist|wie wird|what about|how about|and how)\\b")

    fun weather(input: String, today: LocalDate = LocalDate.now()): RoutedIntent? {
        val t = Normalizer.normalize(input)
        if (t.isBlank() || t.split(' ').size > 9 || otherDomain.containsMatchIn(t)) return null
        val date = DateExtractor.extract(t, today)
        if (date.invalid) return null
        val cue = weatherCue.containsMatchIn(t)
        val cont = continuation.containsMatchIn(t)
        if (!(cont && (date.slot != null || cue)) && !(cue && t.split(' ').size <= 6)) return null
        val advice = buildSet {
            if (nluRegex("\\b(?:jacke|jacket)\\b").containsMatchIn(t)) add(WeatherAdvice.JACKET)
            if (nluRegex("\\b(?:schirm|umbrella|regnet|regnen|regen|rain|raining)\\b").containsMatchIn(t)) add(WeatherAdvice.UMBRELLA)
        }
        // The place comes from the caller's memory; without one the usual question for it follows.
        return RoutedIntent(IntentKind.WEATHER, date.slot ?: org.stypox.dicio.iris.nlu.DateSlot(today, org.stypox.dicio.iris.nlu.Period.NOW), null, clarification = Clarification.PLACE, advice = advice)
    }
}
