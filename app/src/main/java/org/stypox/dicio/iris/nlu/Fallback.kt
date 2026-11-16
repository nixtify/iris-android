package org.stypox.dicio.iris.nlu

/**
 * What Iris does when the network is not sure enough to run a function. Instead of a random "sorry, I can't help" it says
 * WHY it cannot and what would help: a near miss becomes a question ("Meinst du Wecker oder Timer?"), a knowledge question says
 * that it needs the online AI, a fragment asks what it refers to, noise gets an example. Pure and deterministic; the Rust core's
 * `iris_nlu::fallback` decides and phrases it.
 */
/** One scored guess of the network. */
data class Prediction(val label: String, val probability: Float, val margin: Float = 0f)

object Fallback {
    sealed interface Plan {
        data class Run(val label: String) : Plan
        data class Clarify(val first: String, val second: String) : Plan
        data class Suggest(val labels: List<String>) : Plan
        data object Knowledge : Plan
        data object Fragment : Plan
        data object Unknown : Plan
    }

    const val CUTOFF = 0.60f

    fun isQuestion(text: String): Boolean = uniffi.iris_ffi.nluIsQuestion(text)
    fun wordCount(text: String): Int = uniffi.iris_ffi.nluWordCount(text).toInt()

    /**
     * [last] is the function of the previous turn: when the network is unsure and its runner-up is the previous function, the two swap
     * places (a context prior; it never overrides a confident guess). The decision is the core's (`iris_nlu::fallback::plan`).
     */
    fun plan(top0: List<Prediction>, text: String, last: String? = null): Plan =
        parse(org.json.JSONObject(uniffi.iris_ffi.nluFallbackPlan(NluCore.predictions(top0), text, last)))

    /** Whether an unsure sentence is worth a paid request to the online AI: noise from the recogniser is not (the core's rule). */
    fun worthCloud(plan: Plan, text: String): Boolean = uniffi.iris_ffi.nluWorthCloud(json(plan), text)

    /** A real conversation for the online AI ("ich fühle mich heute mies, weil ..."), not a set phrase like "hi". */
    fun conversation(label: String, text: String): Boolean = uniffi.iris_ffi.nluConversation(label, text)

    /** Plain names of what a label does, for questions back to the user. */
    fun name(label: String, de: Boolean): String = uniffi.iris_ffi.nluFunctionName(label, de)

    fun message(plan: Plan, de: Boolean, onlineConfigured: Boolean, lastTopic: String? = null): String =
        uniffi.iris_ffi.nluFallbackMessage(json(plan), de, onlineConfigured, lastTopic)

    private fun parse(o: org.json.JSONObject): Plan = when (o.getString("plan")) {
        "run" -> Plan.Run(o.getString("label"))
        "clarify" -> Plan.Clarify(o.getString("first"), o.getString("second"))
        "suggest" -> o.getJSONArray("labels").let { a -> Plan.Suggest(List(a.length()) { a.getString(it) }) }
        "knowledge" -> Plan.Knowledge
        "fragment" -> Plan.Fragment
        else -> Plan.Unknown
    }

    private fun json(plan: Plan): String = when (plan) {
        is Plan.Run -> org.json.JSONObject().put("plan", "run").put("label", plan.label)
        is Plan.Clarify -> org.json.JSONObject().put("plan", "clarify").put("first", plan.first).put("second", plan.second)
        is Plan.Suggest -> org.json.JSONObject().put("plan", "suggest").put("labels", org.json.JSONArray(plan.labels))
        Plan.Knowledge -> org.json.JSONObject().put("plan", "knowledge")
        Plan.Fragment -> org.json.JSONObject().put("plan", "fragment")
        Plan.Unknown -> org.json.JSONObject().put("plan", "unknown")
    }.toString()
}
