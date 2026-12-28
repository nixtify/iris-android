package app.iris.draft

import app.iris.agent.AgentResult
import org.json.JSONObject

/** What kept a yes from going through: nothing was changed, and the draft goes on waiting. */
internal data class DraftConflicts(val rows: List<Row>, /** How many more there are than [rows] names. */ val more: Int = 0) {
    /** [reason]: the core's code, such as `changed` or `name_taken`. */
    data class Row(val kind: String, val title: String, val reason: String)
}

/** What became of a yes or a no to a draft, read from the actions of a result. */
internal sealed interface DraftOutcome {
    /** It is in the notes and lists now. */
    data object Kept : DraftOutcome
    /** It is gone. [undone]: what the request had changed before it began a draft, which went with it. */
    data class Discarded(val undone: List<String>) : DraftOutcome
    data class Blocked(val conflicts: DraftConflicts) : DraftOutcome

    companion object {
        private const val DRAFT_ACTION = "entry.draft"
        private const val CONFLICTS = "draft_conflicts"

        fun of(done: AgentResult.Done): DraftOutcome? = done.actions.lastOrNull { it.id == DRAFT_ACTION }?.let { of(it.result) }

        fun of(result: JSONObject): DraftOutcome? = when {
            result.optString("draft") == "kept" -> Kept
            result.optString("draft") == "discarded" -> Discarded(titles(result))
            result.optString("error") == CONFLICTS -> result.optJSONArray("rows")?.let { rows ->
                Blocked(DraftConflicts(List(rows.length()) { i ->
                    rows.getJSONObject(i).let { DraftConflicts.Row(it.optString("kind"), it.optString("title"), it.optString("reason")) }
                }, result.optInt("more")))
            }
            else -> null
        }

        private fun titles(result: JSONObject): List<String> = result.optJSONArray("undone")?.let { undone ->
            (0 until undone.length()).mapNotNull { undone.optJSONObject(it)?.optString("title")?.takeIf(String::isNotBlank) }
        }.orEmpty()
    }
}
