package org.stypox.dicio.iris.nlu

import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * The small intent model trained by nlu/train.py: character n-grams + word features, TF-IDF, one linear layer, softmax.
 * No network, no native code; the file is a few MB and loads in well under a second. The feature definition must match
 * nlu/featurize.py exactly (a parity test checks it against the trainer's own numbers).
 */
class IntentClassifier private constructor(
    private val labels: List<String>,
    private val bias: DoubleArray,
    private val idf: HashMap<String, Float>,
    private val weights: HashMap<String, FloatArray>,
) {
    data class Prediction(val label: String, val probability: Float, val margin: Float)

    fun predict(text: String): Prediction? = predictTop(text, 1).firstOrNull()

    /** The [k] most likely functions, best first; the margin of each is its distance to the next one. Empty if no feature is known. */
    fun predictTop(text: String, k: Int): List<Prediction> {
        val counts = HashMap<String, Int>()
        for (f in features(text)) if (idf.containsKey(f)) counts[f] = (counts[f] ?: 0) + 1
        if (counts.isEmpty()) return emptyList()
        var norm = 0.0
        val tf = HashMap<String, Double>(counts.size)
        for ((f, c) in counts) { val v = (1.0 + ln(c.toDouble())) * idf.getValue(f); tf[f] = v; norm += v * v }
        norm = sqrt(norm)
        val z = bias.copyOf()
        for ((f, v) in tf) { val w = weights.getValue(f); val x = v / norm; for (i in z.indices) z[i] += w[i] * x }
        val max = z.max()
        var sum = 0.0
        val p = DoubleArray(z.size) { exp(z[it] - max).also { e -> sum += e } }
        for (i in p.indices) p[i] /= sum
        val order = p.indices.sortedByDescending { p[it] }.take(k.coerceAtLeast(1))
        return order.mapIndexed { r, i -> Prediction(labels[i], p[i].toFloat(), (p[i] - (if (r + 1 < order.size) p[order[r + 1]] else p.filterIndexed { j, _ -> j != i }.max())).toFloat()) }
    }

    companion object {
        private val NON = Regex("[^0-9a-zäöüßà-ÿ]+")
        fun normalize(text: String): String = NON.replace(text.lowercase(Locale.ROOT), " ").trim()

        internal fun features(text: String): List<String> {
            val words = normalize(text).split(' ').filter { it.isNotEmpty() }
            val out = ArrayList<String>()
            for (w in words) {
                val s = " $w "
                for (n in 2..5) for (i in 0..s.length - n) out.add(s.substring(i, i + n))
                out.add("w:$w")
            }
            for (i in 0 until words.size - 1) out.add("b:${words[i]}_${words[i + 1]}")
            return out
        }

        /** Parses the model file; null if it is not one. */
        fun parse(lines: Sequence<String>): IntentClassifier? {
            val it = lines.iterator()
            if (!it.hasNext() || !it.next().startsWith("IRIS-NLU 1")) return null
            val labels = it.next().split(',')
            val bias = it.next().trim().split(' ').map { s -> s.toDouble() }.toDoubleArray()
            val idf = HashMap<String, Float>(16_384); val weights = HashMap<String, FloatArray>(16_384)
            while (it.hasNext()) {
                val line = it.next()
                if (line.isEmpty()) continue
                val parts = line.split('\t')
                if (parts.size != 3) return null
                idf[parts[0]] = parts[1].toFloat()
                weights[parts[0]] = parts[2].split(' ').map { s -> s.toFloat() }.toFloatArray()
            }
            return IntentClassifier(labels, bias, idf, weights)
        }

        fun fromAsset(context: android.content.Context): IntentClassifier? =
            context.assets.open("nlu/intent-model.txt").bufferedReader().useLines { parse(it) }
    }
}
