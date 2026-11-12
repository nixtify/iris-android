package app.iris.brain

/** The network's answer for one sentence: the act (a function or a context operation) and every head, each with its confidence. */
class Understanding(val acts: List<Scored>, val heads: Map<String, Scored>) {
    data class Scored(val label: String, val p: Float)
    val act: Scored get() = acts.first()
    fun head(name: String): String = heads[name]?.label ?: "none"
    override fun toString() = "act=${acts.take(3).joinToString(" ") { "${it.label}@${(it.p * 100).toInt()}" }} " + heads.entries.filter { it.value.label != "none" }.joinToString(" ") { "${it.key}=${it.value.label}" }
}

/** Layout of the single output tensor: where each head's logits start. Parsed from assets/brain/meta.txt. */
class BrainMeta(val labels: Map<String, List<String>>, val offsets: Map<String, Int>, val total: Int) {
    companion object {
        fun parse(lines: List<String>): BrainMeta {
            val labels = LinkedHashMap<String, List<String>>(); val offsets = HashMap<String, Int>(); var total = 0
            for (l in lines) {
                if (l.startsWith("total:")) { total = l.substringAfter(':').trim().toInt(); continue }
                val p = l.split(':', limit = 3)
                if (p.size == 3) { labels[p[0]] = p[2].split(','); offsets[p[0]] = p[1].toInt() }
            }
            return BrainMeta(labels, offsets, total)
        }
    }
}
