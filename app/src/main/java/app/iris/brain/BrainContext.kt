package app.iris.brain

import org.json.JSONArray
import org.json.JSONObject

/**
 * What the conversation looks like at this moment, as the network reads it: the last function, the list on screen with its titles, what Iris is waiting for,
 * and which values are known. The core turns it into the short text the network gets in front of the sentence (`iris_brain::Context::compose`).
 */
data class BrainContext(
    val last: String = "", val last2: String = "", val shown: String = "", val titles: List<String> = emptyList(), val focus: Int = -1,
    val has: List<String> = emptyList(), val age: Int = 0, val expect: String = "", val slot: String = "",
    /** The language of the sentence, for what the core reads in it itself ([Understanding.rulesOut]); the network does not see it. */
    val lang: String = "",
) {
    /** The shape `IrisCore.understand` reads. */
    fun toJson(): String = JSONObject()
        .put("last", last).put("last2", last2).put("shown", shown).put("titles", JSONArray(titles)).put("focus", focus)
        .put("has", JSONArray(has)).put("age", age).put("expect", expect).put("slot", slot).put("lang", lang)
        .toString()
}
