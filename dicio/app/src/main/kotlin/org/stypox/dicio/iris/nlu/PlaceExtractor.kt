package org.stypox.dicio.iris.nlu

import java.util.Locale

data class PlaceExtraction(val place: String?, val needsClarification: Boolean = false)

/** Extract a place slot from clauses, not the entire tail after the first preposition. */
object PlaceExtractor {
    private val introduced = Regex("(?U)\\b(?:in|für|fuer|for)\\s+")
    private val bare = Regex("(?U)^(?:wetter|weather)\\s+")
    private val reference = Regex("(?U)\\b(?:hier|dort|da|here|there)\\b")
    private val clauseBoundary = Regex("(?U)\\b(?:kannst du|könntest du|können sie|can you|could you|would you|" +
        "wie|was|what|how|das wetter|the weather|wetter|weather|wird|werden|ist|is|will|regnet|regnen|rain|raining|" +
        "bin ich|ich bin|i am|i'm|bitte|please|und|and|aber|but|mit dem|with the|" +
        "sag|sagen|erzähl|tell|danke|thanks|here|there|hier|dort)\\b")
    private val currentLocation = Regex("(?U)(?:\\bich bin(?: gerade| jetzt| aktuell| zurzeit| momentan)?|" +
        "\\bich befinde mich(?: gerade| jetzt| aktuell)?|\\bi(?: am|'m)(?: currently| now| staying)?)\\s*$")
    private val notPlaces = setOf("in", "für", "fuer", "for", "mich", "dich", "uns", "mir", "me", "us", "you", "hier", "dort", "here", "there")
    private val lowerWords = setOf("am", "an", "der", "de", "upon", "im", "in", "la", "le", "of")

    /** Compatibility entry point used by short place replies. */
    fun extract(withoutDateAndTime: String): String? = resolve(withoutDateAndTime).place

    fun resolve(withoutDateAndTime: String): PlaceExtraction {
        val t = withoutDateAndTime.replace(Regex("(?U)\\s+"), " ").trim()
        val named = mutableListOf<String>()
        val contextual = mutableListOf<String>()
        var invalid = false
        for (match in introduced.findAll(t)) {
            val tail = t.substring(match.range.last + 1)
            // A request's "for me" or the remaining "for in ..." is not another place.
            if (tail.substringBefore(' ') in notPlaces) continue
            val candidate = city(tail)
            if (candidate == null) {
                if (tail.isNotBlank() && clauseBoundary.find(tail)?.range?.first != 0) invalid = true
            } else if (currentLocation.containsMatchIn(t.substring(0, match.range.first))) contextual.add(candidate)
            else named.add(candidate)
        }
        val direct = named.distinct()
        val contexts = contextual.distinct()
        // An explicit forecast location overrides "I'm in Cologne ... weather in Paris".
        if (direct.size == 1 && !invalid) return PlaceExtraction(direct.single())
        if (direct.size > 1 || invalid) return PlaceExtraction(null, true)
        if (contexts.size == 1) return PlaceExtraction(contexts.single())
        if (contexts.size > 1) return PlaceExtraction(null, true)
        bare.find(t)?.let { match ->
            val tail = t.substring(match.range.last + 1)
            city(tail)?.let { return PlaceExtraction(it) }
            if (tail.isNotBlank() && clauseBoundary.find(tail)?.range?.first != 0) return PlaceExtraction(null, true)
        }
        // Here/there never silently means the configured default city or a guessed GPS location.
        return PlaceExtraction(null, reference.containsMatchIn(t))
    }

    private fun city(tail: String): String? {
        val end = clauseBoundary.find(tail)?.range?.first ?: tail.length
        val city = tail.substring(0, end).trim(' ', '.', '?', '!')
            .replace(Regex("(?U)\\s+(?:um|at|on|am)$"), "").trim()
        if (city.isEmpty() || city.length > 100 || city.any { it.isDigit() }) return null
        val words = city.split(' ')
        if (words.size > 8 || words.first() in notPlaces || city == "da" ||
            Regex("(?U)\\b(?:heute|morgen|today|tomorrow|hours|stunden|es|the|like)\\b").containsMatchIn(city) ||
            Regex("(?U)\\b(?:oder|or)\\s+\\p{L}").containsMatchIn(city)) return null
        return words.mapIndexed { i, word -> if (i > 0 && word in lowerWords) word else word.replaceFirstChar { it.titlecase(Locale.ROOT) } }.joinToString(" ")
    }
}
