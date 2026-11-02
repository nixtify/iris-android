package org.stypox.dicio.iris.nlu

import java.time.Duration

object DurationExtractor {
    private val pattern = Regex("(?U)\\b(\\d{1,4})\\s*(stunden?|hours?|minuten?|minutes?|sekunden?|seconds?)\\b")
    fun extract(text: String): Duration? {
        val matches = pattern.findAll(text).toList()
        if (matches.isEmpty()) return null
        val seconds = matches.sumOf { val n = it.groupValues[1].toLong(); n * when { it.groupValues[2].startsWith("stund") || it.groupValues[2].startsWith("hour") -> 3600; it.groupValues[2].startsWith("min") -> 60; else -> 1 } }
        return seconds.takeIf { it in 1..604800 }?.let(Duration::ofSeconds)
    }
}
