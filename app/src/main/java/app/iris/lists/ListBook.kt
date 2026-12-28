package app.iris.lists

import android.content.Context
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.core.CoreWorkspace.Part
import app.iris.core.EntryCards
import app.iris.local.LocalEntry
import app.iris.notes.Answer
import app.iris.notes.NotesCore
import app.iris.notes.NotesFailed
import app.iris.notes.Refusal
import app.iris.notes.Undone
import app.iris.notes.change
import app.iris.notes.map
import app.iris.notes.query
import app.iris.notes.text
import java.text.NumberFormat
import java.util.Locale
import org.json.JSONObject
import uniffi.iris_ffi.Workspace

/**
 * The lists, read from and written to the core's workspace. Every function may take its time and is never called on the main thread. Each
 * change is one step that can be taken back. When the store cannot do it, [NotesFailed] is thrown.
 */
internal class ListBook(private val context: Context, private val locale: Locale = context.resources.configuration.locales[0]) {
    private val core = NotesCore(context, Part.Lists)

    /** All lists in the order the person gave them, and what can be done with them. */
    class Shown(val lists: List<ItemList>, val access: Access)

    /** Old items that are not in the workspace yet are among them, so that none is out of sight while something keeps them from moving. */
    fun all(): Shown {
        val now = CoreWorkspace.now(context, Part.Lists)
        val kept = now.file?.let(::lists).orEmpty()
        val ids = kept.flatMapTo(HashSet()) { list -> list.items.map { it.id } }
        val left = now.old.filter { it.id !in ids }.groupBy { it.collection }
        val grown = kept.map { list -> list.copy(items = list.items + left[list.name].orEmpty().map(::old)) }
        val names = kept.mapTo(HashSet()) { it.name }
        return Shown(grown + left.filterKeys { it !in names }.map { (name, items) -> ItemList("old:$name", name, items.map(::old)) }, now.access)
    }

    /** Those of [ids] that can be read, by their id. */
    fun items(ids: Collection<String>): Map<String, ListItem> =
        try { all().lists.flatMap { it.items }.filter { it.id in ids }.associateBy { it.id } } catch (_: NotesFailed) { emptyMap() }

    private fun lists(file: Workspace): List<ItemList> {
        val here = CoreWorkspace.here()
        return core.ask(query("lists", "here" to here), file).getJSONArray("lists").map { it.getString("id") }.mapNotNull { id ->
            // one that was deleted in between is no longer there
            core.find(query("list", "id" to id, "here" to here), file)?.let(::list)
        }
    }

    private fun list(o: JSONObject) = ItemList(
        o.getJSONObject("list").getString("id"), o.getJSONObject("list").getString("name"),
        o.getJSONArray("items").map { item(it, "") } + o.getJSONArray("sections").map { section -> section.getJSONArray("items").map { item(it, section.getString("name")) } }.flatten(),
    )

    private fun item(o: JSONObject, section: String): ListItem {
        val quantity = if (o.isNull("quantity")) "" else quantities().format(o.getDouble("quantity"))
        val amount = listOf(quantity, o.getString("unit")).filter(String::isNotEmpty).joinToString(" ")
        return ListItem(o.getString("id"), o.getString("title"), !o.isNull("completed_at"), amount, o.getString("remark"), section, o.text("parent_id"), o.getInt("depth"))
    }

    /** "1,5" and not "1.5000". */
    private fun quantities() = NumberFormat.getInstance(locale).apply { maximumFractionDigits = 3 }

    private fun old(row: LocalEntry) = ListItem(row.id, row.title, !row.pending)

    /** Puts [titles] at the end of the list called [name], above its sections. One that is not there yet is made. */
    fun add(name: String, titles: List<String>): Answer = into(name) { list -> titles.map { change("item.create", "list_id" to list, "title" to it) } }

    /** Stores what was written into [before]. On another list it goes to the end of that one, above its sections. */
    fun save(before: OpenedItem, title: String, list: String): Answer {
        val titled = if (title == before.title) emptyList() else listOf(change("item.update", "id" to before.id, "title" to title))
        val stays = listOf(list.trim(), EntryCards.collectionName(list)).any { it.equals(before.list, ignoreCase = true) }
        val answer = if (stays) core.apply(titled) else into(list) { titled + change("item.place", "id" to before.id, "list_id" to it, "slot" to "last") }
        // somebody deleted it while it was open: what was written is not lost for that
        return if (answer == Answer.Refused(Refusal.Gone)) add(list, listOf(title)) else answer
    }

    /** Carries out [changes] with the id of the list called [name], which is made for them when there is none. */
    private fun into(name: String, changes: (id: String) -> List<JSONObject>): Answer {
        val plain = EntryCards.collectionName(name).ifEmpty { name.trim() }
        (find(name.trim()) ?: find(plain))?.let { return core.apply(changes(it)) }
        val answer = core.apply(change("list.create", "name" to plain), changes)
        // the store takes more names for the same than this does, and says which list it means
        val same = ((answer as? Answer.Refused)?.why as? Refusal.NameTaken)?.name ?: return answer
        return find(same)?.let { core.apply(changes(it)) } ?: answer
    }

    private fun find(name: String): String? {
        val lists = core.ask(query("lists", "here" to CoreWorkspace.here())).getJSONArray("lists").map { it.getString("id") to it.getString("name") }
        return lists.firstOrNull { it.second.equals(name, ignoreCase = true) }?.first
    }

    /** Ticked off, an item takes those below it along; opened again, the one it is below. */
    fun check(item: String, done: Boolean): Answer = core.apply(change("item.check", "id" to item, "done" to done))

    /** With everything below them. */
    fun delete(items: List<String>): Answer = core.apply(items.map { change("item.delete", "id" to it, "with_subtasks" to true) })

    fun deleteList(id: String): Answer = core.apply(change("list.delete", "id" to id, "with_content" to true))

    fun undo(step: String): Undone = core.undo(step)
}
