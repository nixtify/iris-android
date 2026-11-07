package org.stypox.dicio.iris.dialog

import org.stypox.dicio.iris.nlu.Clarification
import org.stypox.dicio.iris.nlu.DurationExtractor
import org.stypox.dicio.iris.nlu.Normalizer
import org.stypox.dicio.iris.nlu.PlaceExtractor
import org.stypox.dicio.iris.nlu.RoutedIntent
import org.stypox.dicio.iris.nlu.TimeExtractor
import org.stypox.dicio.iris.nlu.nluRegex

/** The answer to "At what time?", "For how long?", "Which place?": the network said it IS an answer; the typed parsers read the value. Null if no valid value is in it. */
object SlotFill {
    fun apply(previous: RoutedIntent, input: String): RoutedIntent? {
        val t = Normalizer.normalize(input)
        return when (previous.clarification) {
            Clarification.PLACE, Clarification.PLACE_UNCLEAR -> {
                // The network said this IS the place; the extractor knows common forms, otherwise a short answer is taken as the name (the weather source matches it or says it has no such place).
                val bare = input.trim().trimEnd('.', '!', '?', ',').replace(Regex("(?iu)^(?:in|im|bei|at|for|nach|near|it'?s|it is|das ist|ich bin in)\\s+"), "").trim()
                (PlaceExtractor.extract("wetter in $t") ?: bare.takeIf { it.length in 2..40 && it.none { c -> c.isDigit() } && it.split(' ').size <= 4 })
                    ?.let { previous.copy(place = it, clarification = null) }
            }
            Clarification.TIME, Clarification.INVALID_TIME -> {
                val time = TimeExtractor.extract(if (t.matches(nluRegex("\\d{1,2}"))) "um $t" else t)
                if (time.time != null && !time.invalid && !time.ambiguous) previous.copy(time = time.time, clarification = null) else null
            }
            Clarification.DURATION -> DurationExtractor.extract(t)?.let { previous.copy(duration = it, clarification = null) }
            Clarification.INVALID_DATE, null -> null
        }
    }
}
