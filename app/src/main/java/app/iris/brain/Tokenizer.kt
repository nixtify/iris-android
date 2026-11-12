package app.iris.brain

import java.text.Normalizer

/**
 * Unigram tokenizer over the pruned piece table (assets/brain/pieces.tsv). Must give exactly the same ids as nlu/brain/tok.py:
 * NFKC + lower case, split on whitespace, each word gets the '▁' prefix and is segmented by Viterbi (best total score). The golden test checks it.
 */
class Tokenizer(pieces: List<Pair<String, Double>>) {
    private val id = HashMap<String, Int>(pieces.size * 2)
    private val score = DoubleArray(pieces.size)
    private val maxLen: Int
    val unk: Int

    init {
        var m = 0
        pieces.forEachIndexed { i, (p, s) -> id[p] = i; score[i] = s; m = maxOf(m, p.codePointCount(0, p.length)) }
        maxLen = m
        unk = id.getValue("<unk>")
    }

    fun norm(text: String): List<String> =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(java.util.Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun word(w: String): List<Int> {
        val cps = ("▁$w").codePoints().toArray()
        val n = cps.size
        val best = DoubleArray(n + 1) { -1e18 }
        val back = IntArray(n + 1)
        best[0] = 0.0
        for (i in 0 until n) {
            if (best[i] <= -1e17) continue
            for (j in i + 1..minOf(n, i + maxLen)) {
                val pid = id[String(cps, i, j - i)] ?: continue
                val v = best[i] + score[pid]
                if (v > best[j]) { best[j] = v; back[j] = i }
            }
            if (best[i] - 100.0 > best[i + 1]) { best[i + 1] = best[i] - 100.0; back[i + 1] = i }
        }
        val out = ArrayList<Int>()
        var j = n
        while (j > 0) { val i = back[j]; out.add(id[String(cps, i, j - i)] ?: unk); j = i }
        out.reverse()
        return out
    }

    fun encode(text: String): List<Int> = norm(text).flatMap { word(it) }

    companion object {
        fun parse(lines: Sequence<String>): Tokenizer = Tokenizer(lines.filter { it.isNotEmpty() }.map { l -> val t = l.lastIndexOf('\t'); l.substring(0, t) to l.substring(t + 1).toDouble() }.toList())
    }
}
