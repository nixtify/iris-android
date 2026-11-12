package org.stypox.dicio.iris.dialogue

import java.text.Normalizer
import java.util.Locale

/** Context-only corrections. Never rewrite names, dictated messages or arbitrary command text. */
object DialogReply {
    fun normalize(input: String): String = Normalizer.normalize(input, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(Regex("[\\p{P}\\p{Z}\\s]+"), " ").trim()
    private val yes = setOf("ja", "j a", "y a", "ya", "yeah", "yes", "yep", "yup", "jawohl", "jap", "jup", "okay", "ok", "klar", "bitte ja", "ja bitte", "ja mach das", "mach das", "mach mal", "go ahead", "yes please", "sure", "do it", "affirmative", "for sure", "certainly", "proceed", "continue", "lets go", "let s go", "go for it", "weitermachen", "mach weiter", "allerdings", "positiv")
    private val no = setOf("nein", "nö", "nee", "no", "nope", "nah", "nein danke", "no thanks", "nicht machen", "lass mal", "doch nicht", "negativ", "negative", "do not", "don t", "dont", "abbrechen", "abbruch", "cancel", "never mind", "vergiss es", "stop", "stopp", "halt", "quit")
    fun confirmation(input: String): Boolean? = normalize(input).let { when (it) { in yes -> true; in no -> false; else -> null } }
    fun cancel(input: String): Boolean = normalize(input) in setOf("abbrechen", "abbruch", "vergiss es", "cancel", "never mind")
    private val ordinals = mapOf("erst" to 1, "zweit" to 2, "dritt" to 3, "viert" to 4, "fünft" to 5, "fuenft" to 5,
        "sechst" to 6, "siebt" to 7, "acht" to 8, "neunt" to 9, "zehnt" to 10)
    private val english = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth")
    fun ordinal(input: String): Int? {
        if (Regex("(^|\\s)[−-]\\s*\\d").containsMatchIn(input)) return null
        var t = normalize(input)
        t = t.replace(Regex("^(?:(?:bitte|nimm|nehme|wähle|waehle|den|die|das|der|dem|kontakt|nummer|number|the|choose|pick|please) )+"), "")
            .replace(Regex(" (?:kontakt|nummer|number|one|bitte|please)$"), "")
        t.toIntOrNull()?.let { return it.takeIf { n -> n in 1..99 } }
        val cardinal = mapOf("eins" to 1, "ein" to 1, "zwei" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6, "sieben" to 7, "acht" to 8, "neun" to 9, "zehn" to 10,
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10)
        cardinal[t]?.let { return it }
        english.indexOf(t).takeIf { it >= 0 }?.let { return it + 1 }
        Regex("^(\\d{1,2})(?:st|nd|rd|th)$").matchEntire(t)?.let { return it.groupValues[1].toInt().takeIf { n -> n > 0 } }
        return ordinals.entries.firstOrNull { (stem, _) -> t == stem || t in listOf(stem+"e", stem+"en", stem+"er", stem+"es", stem+"em") }?.value
    }
}
