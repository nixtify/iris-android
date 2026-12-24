package app.iris.notes

import android.content.Context
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.local.LocalEntry
import java.time.Instant
import org.json.JSONObject

/**
 * The notes with their whole text, read from and written to the core's workspace. Every function may take its time and is never called on
 * the main thread. Each change is one step that can be taken back. When the store cannot do it, [NotesFailed] is thrown.
 */
internal class NoteBook(private val context: Context, private val core: NotesCore = NotesCore(context)) {
    /** All notes, the one changed last first, and what can be done with them. */
    class Shown(val notes: List<Note>, val access: Access)

    /** Old notes that are not in the workspace yet are among them, so that none is out of sight while something keeps them from moving. */
    fun all(): Shown {
        val now = CoreWorkspace.now(context)
        val kept = now.file?.let { file -> core.ask(query("notes"), file).getJSONArray("notes").map(::note) }.orEmpty()
        val ids = kept.mapTo(HashSet()) { it.id }
        return Shown((kept + now.old.filter { it.id !in ids }.map(::old)).sortedByDescending { it.modified }, now.access)
    }

    /** Null when it is not there (any more). */
    fun note(id: String): Note? {
        val now = CoreWorkspace.now(context)
        return now.file?.let { file -> core.find(query("note", "id" to id), file) }?.let { note(it.getJSONObject("note")) } ?: now.old.firstOrNull { it.id == id }?.let(::old)
    }

    /** Stores what was written into [before], or a new note in [folder] when that is null. A blank [title] is made of the text. */
    fun save(before: Note?, folder: String?, title: String, text: String): Answer {
        val named = title.trim().ifEmpty { Note.titleOf(text) }
        if (before == null) return create(folder, named, text)
        // only what is different: the rest may have been changed elsewhere in the meantime
        val body = text.takeIf { it != before.text }
        val name = named.takeIf { it != before.title && !(title.isBlank() && body == null && before.untitled) }
        if (body == null && name == null) return Answer.Done(null)
        val answer = core.apply(change("note.update", "id" to before.id).putOpt("body", body).putOpt("title", name))
        // somebody deleted it while it was open: what was written is not lost for that
        return if (answer == Answer.Refused(Refusal.Gone)) create(folder, named, text) else answer
    }

    /** At the top level when [folder] is gone. */
    private fun create(folder: String?, title: String, text: String): Answer {
        fun into(place: String?) = core.apply(change("note.create", "folder_id" to place, "title" to title, "body" to text))
        val answer = into(folder)
        return if (folder != null && answer == Answer.Refused(Refusal.Gone)) into(null) else answer
    }

    private fun note(o: JSONObject) = Note(
        o.getString("id"), o.getString("title"), o.getString("body"), Instant.ofEpochMilli(o.getLong("created_at")), Instant.ofEpochMilli(o.getLong("modified_at")),
        o.getBoolean("pinned"), o.texts("tags"),
    )

    private fun old(row: LocalEntry) = Instant.ofEpochMilli(row.createdAt).let { Note(row.id, Note.titleOf(row.title), row.title, it, it) }
}
