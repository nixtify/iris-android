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
            Clarification.PLACE, Clarification.PLACE_UNCLEAR -> PlaceExtractor.extract("wetter in $t")?.let { previous.copy(place = it, clarification = null) }
            Clarification.TIME, Clarification.INVALID_TIME -> {
                val time = TimeExtractor.extract(if (t.matches(nluRegex("\\d{1,2}"))) "um $t" else t)
                if (time.time != null && !time.invalid && !time.ambiguous) previous.copy(time = time.time, clarification = null) else null
            }
            Clarification.DURATION -> DurationExtractor.extract(t)?.let { previous.copy(duration = it, clarification = null) }
            Clarification.INVALID_DATE, null -> null
        }
    }
}
