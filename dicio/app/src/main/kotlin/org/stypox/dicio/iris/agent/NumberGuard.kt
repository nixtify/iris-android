package org.stypox.dicio.iris.agent

/**
 * Small models paraphrase tool results and sometimes change numbers. Whenever a tool delivered
 * facts, every number in a spoken sentence must also occur in a tool result (or the user's own
 * words) - as digits ("12") or as German number words ("zwölf", "fünfundzwanzig").
 * Otherwise the sentence is replaced by the tool's own text.
 */
object NumberGuard {
    private val digits = Regex("\\d+(?:[.,]\\d+)?")

    private val units = mapOf(
        "null" to 0, "eins" to 1, "zwei" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6, "sieben" to 7,
        "acht" to 8, "neun" to 9, "zehn" to 10, "elf" to 11, "zwölf" to 12, "dreizehn" to 13, "vierzehn" to 14,
        "fünfzehn" to 15, "sechzehn" to 16, "siebzehn" to 17, "achtzehn" to 18, "neunzehn" to 19,
    )
    private val tens = mapOf(
        "zwanzig" to 20, "dreißig" to 30, "vierzig" to 40, "fünfzig" to 50, "sechzig" to 60, "siebzig" to 70,
        "achtzig" to 80, "neunzig" to 90,
    )
    private val unitsForCompound = units + mapOf("ein" to 1)
    private val tensAlt = tens.keys.joinToString("|")
    private val unitAlt = unitsForCompound.keys.sortedByDescending { it.length }.joinToString("|")
    private val compound = Regex("\\b($unitAlt)und($tensAlt)\\b")
    private val simple = Regex("\\b(${(units.keys + tens.keys).sortedByDescending { it.length }.joinToString("|")})\\b")

    private fun normalize(n: String): String = n.replace(',', '.').let {
        if (it.contains('.')) it.trimEnd('0').trimEnd('.') else it
    }.trimStart('0').ifEmpty { "0" }

    fun numbers(text: String): Set<String> {
        val out = HashSet<String>()
        digits.findAll(text).forEach { out.add(normalize(it.value)) }
        val t = text.lowercase()
        compound.findAll(t).forEach { m -> out.add((unitsForCompound[m.groupValues[1]]!! + tens[m.groupValues[2]]!!).toString()) }
        // remove compounds before looking for simple words so "fünfundzwanzig" is not read as 25 plus 5
        val rest = compound.replace(t, " ")
        simple.findAll(rest).forEach { m -> out.add((units[m.value] ?: tens[m.value]!!).toString()) }
        return out
    }

    /** @return true if [answer] contains no number that is absent from [allowedSources]. */
    fun isConsistent(answer: String, allowedSources: List<String>): Boolean {
        val allowed = allowedSources.flatMap { numbers(it) }.toSet()
        return numbers(answer).all { it in allowed }
    }
}
