package app.iris.assistant

import android.content.Context
import app.iris.brain.BrainInfo

/**
 * What answered the current line, for the optional log and diagnostics: the route (local, ai, ai_failed, ...), why, which
 * skill, and what the network saw (its best guesses with confidence, the heads, the plan, which path answered).
 * No question, no answer, no conversation content.
 */
internal class TurnLog(private val context: Context) {
    var route = "local"
    var reason = ""
    var skill = ""
    /** Skills whose data the answer holds besides [skill]: what it repeats ("Sag das nochmal"). Decides what may be kept ([Privacy]). */
    val holds = mutableSetOf<String>()
    val skills: Set<String> get() = holds + skill
    /** Place names said in the current line; masked in the log. */
    val places = mutableListOf<String>()
    /** The core's name of the action that shows what the phone's answer showed, where [skill] does not tell it ([PhoneLookup]). */
    var action = ""
    var netTop = ""
    var netPlan = ""
    var netPath = ""
    var netHeads = ""

    /** A new line starts: nothing of the last one is kept. */
    fun reset() {
        route = "local"; reason = ""; skill = ""; holds.clear(); places.clear(); action = ""; netTop = ""; netPlan = ""; netPath = ""; netHeads = ""
    }

    /** The network's view of the line, for the on-device log. */
    fun netNote(): String =
        "top3: ${netTop.ifBlank { "-" }} | heads: ${netHeads.ifBlank { "-" }} | plan: ${netPlan.ifBlank { "-" }} | path: ${netPath.ifBlank { "-" }} | model: ${BrainInfo.line(context)}"

    /** What answered the line (for tests and diagnostics): route, skill and the network's view. */
    fun note(): String = "route=$route reason=$reason skill=$skill ${netNote()}"
}
