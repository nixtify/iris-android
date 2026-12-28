package app.iris.ui.preview

import android.content.Context
import app.iris.agent.AgentResult
import app.iris.draft.DraftConflicts
import app.iris.draft.DraftCounts
import com.anisync.android.R
import org.json.JSONObject

/**
 * What the panel says of a draft before its rows are read: from the arguments of the question, which the core counted in the draft. The
 * rows themselves come from the core's workspace when the panel is open ([draft]).
 */
internal data class DraftSummary(
    val draft: AgentResult.DraftRef,
    val counts: DraftCounts,
    /** What the same request has done already and a no leaves, in words. */
    val done: List<String>,
    val conflicts: DraftConflicts?,
) {
    /** "+2 −1 ~1 ↕2 →1", for where there is no room for words. */
    val symbols: String = listOf("+" to counts.added, "−" to counts.removed, "~" to counts.changed, "↕" to counts.moved, "→" to counts.merged)
        .filter { it.second > 0 }.joinToString(" ") { (sign, n) -> "$sign$n" }

    companion object {
        private val NOTES = setOf("note", "folder", "note_tag")
        private val LISTS = setOf("list", "section", "list_item", "task", "task_tag")

        fun title(context: Context, args: JSONObject): String {
            val tables = args.optJSONObject("counts")?.keys()?.asSequence()?.toSet().orEmpty()
            val notes = tables.any { it in NOTES }
            val lists = tables.any { it in LISTS }
            return context.getString(if (notes && lists) R.string.draft_title_both else if (lists) R.string.draft_title_lists else R.string.draft_title_notes)
        }

        /** "Not applied yet", and what would be deleted, which must be seen before any yes. */
        fun pending(context: Context, args: JSONObject): String {
            val counts = args.optJSONObject("counts")
            fun removed(table: String) = counts?.optJSONObject(table)?.optInt("removed") ?: 0
            // a note that stays but loses words counts as deleted, the core lists it apart
            val notes = removed("note") + (args.optJSONArray("loses_text")?.length() ?: 0)
            val others = counts?.keys()?.asSequence()?.filter { it != "note" }?.sumOf(::removed) ?: 0
            val resources = context.resources
            return listOfNotNull(
                context.getString(R.string.draft_not_yet),
                notes.takeIf { it > 0 }?.let { resources.getQuantityString(R.plurals.draft_deletes_notes, it, it) },
                others.takeIf { it > 0 }?.let { resources.getQuantityString(R.plurals.draft_deletes_other, it, it) },
            ).joinToString(" · ")
        }

        fun of(context: Context, question: AgentResult.Question, conflicts: DraftConflicts?): DraftSummary? {
            val draft = question.draft ?: return null
            val counts = question.args.optJSONObject("counts")
            val total = counts?.keys()?.asSequence()?.map { counts.getJSONObject(it) }?.fold(DraftCounts()) { sum, o ->
                sum + DraftCounts(o.optInt("added"), o.optInt("removed"), o.optInt("merged"), o.optInt("changed"), o.optInt("moved"), o.optInt("unchanged"))
            } ?: DraftCounts()
            val done = question.args.optJSONArray("done")?.let { list -> List(list.length()) { done(context, list.getString(it)) } }.orEmpty()
            return DraftSummary(draft, total, done.distinct(), conflicts)
        }

        private fun done(context: Context, action: String): String = when (action.substringBefore('.')) {
            "timer" -> context.getString(R.string.draft_done_timer)
            "alarm" -> context.getString(R.string.draft_done_alarm)
            "reminder" -> context.getString(R.string.draft_done_reminder)
            "calendar" -> context.getString(R.string.draft_done_event)
            else -> action
        }
    }
}
