package app.iris.agent

import android.content.Context
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import org.json.JSONObject

/** A question about a reminder without the time in it, which depends on when the test runs. */
internal fun String.withoutTime(): String = replace(Regex(" \\([^()]*\\)"), "")

/**
 * Reminders as the thing a test asks to have deleted: deleting one is a single action that asks first. Notes and list items are not, since
 * a yes about them is a yes to a proposal ([app.iris.ui.AgentDraftTest]).
 */
internal class Due(context: Context) {
    private val store = LocalStore(context)

    fun add(vararg titles: String) = titles.forEach { store.put(LocalEntry(kind = EntryKind.REMINDER, title = it, dueAt = System.currentTimeMillis() + 3 * 3_600_000)) }

    /** How the model names the one called [title]. */
    fun named(title: String): JSONObject = JSONObject().put("title", title)

    fun texts(): Set<String> = store.all(EntryKind.REMINDER).mapTo(HashSet()) { it.title }
}
