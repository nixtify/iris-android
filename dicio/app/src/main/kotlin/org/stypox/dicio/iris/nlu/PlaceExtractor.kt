package org.stypox.dicio.iris.nlu

import java.util.Locale

object PlaceExtractor {
    fun extract(withoutDateAndTime: String): String? {
        val t = withoutDateAndTime.replace(Regex("(?U)\\s+"), " ").trim()
        val introduced = Regex("(?U)\\b(?:in|für|fuer|for)\\s+(.+)$").find(t)?.groupValues?.get(1)
        val bare = if (introduced == null) Regex("(?U)^(?:wetter|weather)\\s+(.+)$").find(t)?.groupValues?.get(1) else null
        val city = (introduced ?: bare)?.replace(Regex("(?U)\\s+(?:um|at|on|am)$"), "")?.replace(Regex("(?U)\\s+(?:bitte|please)$"), "")?.trim(' ', '.', '?', '!') ?: return null
        if (city.isEmpty() || city.length > 100 || city.any { it.isDigit() } || Regex("(?U)\\b(?:heute|morgen|today|tomorrow|wetter|weather|regnen|rain|hours|stunden|es|the|like|werden|wird|ist)\\b").containsMatchIn(city)) return null
        val lowerWords = setOf("am", "an", "der", "de", "upon", "im", "in", "la", "le")
        return city.split(' ').mapIndexed { i, word -> if (i > 0 && word in lowerWords) word else word.replaceFirstChar { it.titlecase(Locale.ROOT) } }.joinToString(" ")
    }
}
