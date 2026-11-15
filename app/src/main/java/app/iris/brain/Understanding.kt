package app.iris.brain

import org.json.JSONObject

/** The network's answer for one sentence: the act (a function or a context operation) and every head, each with its confidence. */
class Understanding(val acts: List<Scored>, val heads: Map<String, Scored>) {
    data class Scored(val label: String, val p: Float)
    val act: Scored get() = acts.first()
    fun head(name: String): String = heads[name]?.label ?: "none"
    override fun toString() = "act=${acts.take(3).joinToString(" ") { "${it.label}@${(it.p * 100).toInt()}" }} " + heads.entries.filter { it.value.label != "none" }.joinToString(" ") { "${it.key}=${it.value.label}" }

    companion object {
        /** The JSON of `IrisCore.understand`: `{"acts": [{"label","p"}], "heads": {"name": {"label","p"}}}`. Null when it holds no act. */
        fun parse(json: String): Understanding? {
            val o = JSONObject(json)
            fun scored(s: JSONObject) = Scored(s.getString("label"), s.getDouble("p").toFloat())
            val a = o.getJSONArray("acts")
            val acts = List(a.length()) { scored(a.getJSONObject(it)) }
            if (acts.isEmpty()) return null
            val h = o.getJSONObject("heads")
            val heads = h.keys().asSequence().associateWith { scored(h.getJSONObject(it)) }
            return Understanding(acts, heads)
        }
    }
}
