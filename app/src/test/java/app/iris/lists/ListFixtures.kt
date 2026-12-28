package app.iris.lists

import android.content.ContentValues
import android.content.Context
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import app.iris.notes.Answer
import app.iris.notes.NoteFixtures
import org.json.JSONArray
import org.json.JSONObject

/** The lists of a test: none in the workspace, nothing in the old table. */
internal class ListFixtures(private val context: Context) {
    private val store get() = LocalStore(context)
    val book = ListBook(context)

    /** The notes go too: both are in the same file. */
    fun clear() = NoteFixtures(context).clear()

    /** A row as the app wrote it before the core kept the lists. */
    fun old(id: String, title: String, list: String = "Einkauf", done: Boolean = false, at: Long = 1_700_000_000_000) {
        store.rows.insertOrThrow("entries", null, ContentValues().apply {
            put("id", id); put("kind", EntryKind.LIST_ITEM.name); put("title", title); put("collection_name", list); put("zone", "Europe/Berlin")
            put("repeat_rule", ""); put("pending", if (done) 0 else 1); put("anchor_time", ""); put("created_at", at)
        })
    }

    fun oldRows(): List<String> = store.all(EntryKind.LIST_ITEM).map { it.id }

    fun fill(vararg titles: String, list: String = "Einkauf") = check(book.add(list, titles.toList()) is Answer.Done)

    /** The names of the lists. */
    fun names(): List<String> = book.all().lists.map { it.name }
    /** Everything on them, each with the name of its list. */
    fun items(): List<Pair<String, ListItem>> = book.all().lists.flatMap { list -> list.items.map { list.name to it } }
    fun titles(): List<String> = items().map { it.second.title }
    fun item(title: String): ListItem = items().single { it.second.title == title }.second

    /** How the model names the item [title]: by the beginning of its id. */
    fun named(title: String): String = item(title).id.take(8)

    companion object {
        /** What the model puts on a list. */
        fun added(list: String, vararg titles: String): JSONObject = JSONObject().put("list", list).put("items", JSONArray(titles.map { JSONObject().put("title", it) }))
    }
}
