package app.iris.notes

import android.content.Context
import androidx.core.content.edit
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.ui.list.Found
import app.iris.ui.list.Piece
import app.iris.ui.list.Sorting
import java.time.Instant
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** The notes in the core's workspace. When the store cannot do it, [NotesFailed] is thrown. */
internal class CoreShelf(private val context: Context) : NoteShelf {
    private val core = NotesCore(context)
    private val book = NoteBook(context, core)
    /** Only the order of the top level, which has no row in the store that could keep it. */
    private val kept get() = context.applicationContext.getSharedPreferences("iris-notes", Context.MODE_PRIVATE)

    override fun folder(id: String?): Folder? {
        val now = CoreWorkspace.now(context, CoreWorkspace.Part.Notes)
        if (now.access != Access.Full) return if (id == null) flat() else null
        val found = core.find(sorted("folder", "id" to id), checkNotNull(now.file)) ?: return null
        val way = found.getJSONArray("path").map { Place(it.getString("id"), it.getString("name")) }
        val top = Place(null, "")
        val inbox = inbox()
        return Folder(
            way.lastOrNull() ?: top, if (way.isEmpty()) emptyList() else listOf(top) + way.dropLast(1),
            Sorting(sort(found.getString("sort")), found.getBoolean("desc")),
            found.getJSONArray("folders").map { FolderLine(it.getString("id"), it.getString("name"), it.getInt("notes"), it.getString("id") == inbox) },
            found.getJSONArray("notes").map(::line), isInbox = id != null && id == inbox,
        )
    }

    /** The folder for notes without a place, once there is one. */
    private fun inbox(): String? = core.ask(query("about")).text("inbox")

    /** Whatever can be read, while the notes cannot be changed: the folders could not be used anyway, and old notes are in none. */
    private fun flat(): Folder {
        val all = try { book.all() } catch (_: NotesFailed) { NoteBook.Shown(emptyList(), Access.Closed) }
        val lines = all.notes.map { NoteLine(it.id, it.heading, it.rest.lineSequence().first().trim(), it.created, it.modified) }
        return Folder(Place(null, ""), emptyList(), TopLevelSorting, emptyList(), lines, all.access)
    }

    override fun note(id: String): Note? = book.note(id)
    override fun begin(folder: String?, title: String, text: String): Written = book.begin(folder, title, text)
    override fun write(id: String, title: String?, text: String?, step: String?): Written = book.write(id, title, text, step)
    override fun again(note: Note): Written = book.again(note)
    override fun end(step: String) = core.end(step)

    override fun search(query: String): Found<NoteHit> {
        val found = core.ask(query("search", "text" to query))
        val hits = found.getJSONArray("hits").map { NoteHit(it.getJSONObject("note").getString("id"), pieces(it.getJSONArray("title")), pieces(it.getJSONArray("found")), it.texts("path")) }
        return Found(query, hits, found.getInt("total"), found.texts("left_out"))
    }

    override fun folders(): List<FolderName> = core.ask(sorted("folders")).getJSONArray("folders").map { FolderName(it.getString("id"), it.getString("name"), it.getInt("depth")) }

    override fun tags(notes: Set<String>): List<TagUse> = core.ask(query("tags", "notes" to JSONArray(notes))).getJSONArray("tags").map { TagUse(it.getString("name"), it.getInt("notes")) }

    override fun sort(folder: String?, sorting: Sorting<NoteSort>) {
        if (folder == null) kept.edit { putString("sort", name(sorting.by)); putBoolean("desc", sorting.desc) }
        else core.apply(change("folder.update", "id" to folder, "sort" to name(sorting.by), "desc" to sorting.desc))
    }

    override fun place(line: Line, folder: String?, behind: String?) {
        core.apply(placed(line.id, line is FolderLine, folder).put("slot", if (behind == null) "first" else JSONObject().put("after", behind)))
    }

    override fun create(parent: String?, name: String): Answer =
        core.apply(change("folder.create", "parent_id" to parent, "name" to name, "sort" to name(TopLevelSorting.by), "desc" to TopLevelSorting.desc))

    override fun rename(folder: String, name: String): Answer = core.apply(change("folder.update", "id" to folder, "name" to name))

    override fun move(ids: Set<String>, to: String?): Answer {
        val folders = folders().mapTo(HashSet()) { it.id }
        return core.apply(ids.map { placed(it, it in folders, to) })
    }

    override fun tag(notes: Set<String>, add: Set<String>, remove: Set<String>): Answer = core.apply(notes.map { id ->
        // one that a note does not have cannot be taken from it
        val has = if (remove.isEmpty()) emptyList() else book.note(id)?.tags.orEmpty()
        change("note.tag", "id" to id, "add" to JSONArray(add), "remove" to JSONArray(has.filter { it in remove }))
    })

    override fun pin(note: String, pinned: Boolean): Answer = core.apply(change("note.update", "id" to note, "pinned" to pinned))

    override fun delete(ids: Set<String>): Answer {
        val folders = folders().mapTo(HashSet()) { it.id }
        val stays = inbox()?.takeIf { it in ids }?.let(::folder)?.takeIf { it.itself(ids)?.stays == true }
        val gone = if (stays == null) ids else ids - checkNotNull(stays.at.id) + (stays.folders + stays.notes).map { it.id }
        return core.apply(gone.map { if (it in folders) change("folder.delete", "id" to it, "with_content" to true) else change("note.delete", "id" to it) })
    }

    override fun undo(step: String): Undone = core.undo(step)

    private fun placed(id: String, isFolder: Boolean, to: String?) = if (isFolder) change("folder.place", "id" to id, "parent_id" to to) else change("note.place", "id" to id, "folder_id" to to)

    /** [what] in the order of the top level, which has to be told with every question. */
    private fun sorted(what: String, vararg with: Pair<String, Any?>) = query(what, *with, "sort" to (kept.getString("sort", null) ?: name(TopLevelSorting.by)), "desc" to kept.getBoolean("desc", TopLevelSorting.desc))

    private fun name(sort: NoteSort) = sort.name.lowercase(Locale.ROOT)
    private fun sort(name: String) = NoteSort.entries.first { name(it) == name }

    private fun line(o: JSONObject) = NoteLine(
        o.getString("id"), o.getString("title"), o.getString("preview"), Instant.ofEpochMilli(o.getLong("created_at")), Instant.ofEpochMilli(o.getLong("modified_at")),
        o.getBoolean("pinned"), o.texts("tags"),
    )

    private fun pieces(o: JSONArray): List<Piece> = o.map { Piece(it.getString("text"), it.getBoolean("hit")) }
}
