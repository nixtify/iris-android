package org.stypox.dicio.iris.nlu

import java.text.Normalizer as UnicodeNormalizer
import java.util.Locale

object Normalizer {
    private val smallDe = listOf("null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf", "dreizehn", "vierzehn", "fünfzehn", "sechzehn", "siebzehn", "achtzehn", "neunzehn")
    private val smallEn = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val numbers = buildMap {
        smallDe.forEachIndexed { n, word -> put(word, n) }; smallEn.forEachIndexed { n, word -> put(word, n) }
        listOf("zwanzig", "dreißig", "vierzig", "fünfzig", "sechzig", "siebzig", "achtzig", "neunzig").forEachIndexed { index, tens ->
            val n = (index + 2) * 10; put(tens, n)
            for (unit in 1..9) put((if (unit == 1) "ein" else smallDe[unit]) + "und" + tens, n + unit)
        }
        listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety").forEachIndexed { index, tens ->
            val n = (index + 2) * 10; put(tens, n)
            for (unit in 1..9) put("$tens ${smallEn[unit]}", n + unit)
        }
        put("ein", 1); put("eine", 1); put("einen", 1); put("einer", 1)
    }
    private val numberPattern = Regex("(?U)(?<![\\p{L}\\d])(?:" + numbers.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}\\d])")
    fun normalize(input: String): String {
        val text = UnicodeNormalizer.normalize(input.take(4000), UnicodeNormalizer.Form.NFC).lowercase(Locale.ROOT)
            .replace('’', '\'').replace('-', ' ').replace(Regex("(?U)[^\\p{L}\\p{N}:' .]"), " ").replace(Regex("(?U)\\s+"), " ").trim()
        return numberPattern.replace(text) { numbers.getValue(it.value).toString() }.replace(Regex("(?U)[.?!]+$"), "").trim()
    }
}
