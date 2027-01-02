package app.iris.notes

import android.content.Context
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.local.LocalEntry
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/**
 * The notes with their whole text, read from and written to the core's workspace. Every function may take its time and is never called on
 * the main thread. When the store cannot do it, [NotesFailed] is thrown.
 */
internal class NoteBook(private val context: Context, private val core: NotesCore = NotesCore(context)) {
    /** All notes, the one changed last first, and what can be done with them. */
    class Shown(val notes: List<Note>, val access: Access)

    /** Old notes that are not in the workspace yet are among them, so that none is out of sight while something keeps them from moving. */
    fun all(): Shown {
        val now = CoreWorkspace.now(context, CoreWorkspace.Part.Notes)
        val kept = now.file?.let { file -> core.ask(query("notes"), file).getJSONArray("notes").map { note(it) } }.orEmpty()
        val ids = kept.mapTo(HashSet()) { it.id }
        return Shown((kept + now.old.filter { it.id !in ids }.map(::old)).sortedByDescending { it.modified }, now.access)
    }

    /** Null when it is not there (any more). That a file which cannot be opened does not have it, nobody knows. */
    fun note(id: String): Note? {
        val now = CoreWorkspace.now(context, CoreWorkspace.Part.Notes)
        return now.file?.let { file -> core.find(query("note", "id" to id), file) }?.let { note(it.getJSONObject("note"), it.getJSONArray("path").map { place -> place.getString("name") }) } 
            ?: now.old.firstOrNull { it.id == id }?.let(::old) ?: if (now.file == null) throw NotesFailed("closed") else null
    }

    /** A new note in [folder], at the top level when that is gone. Like [write] it leaves its step open. */
    fun begin(folder: String?, title: String, text: String): Written {
        fun into(place: String?) = core.write(listOf(change("note.create", "folder_id" to place, "title" to title, "body" to text)), null, Written::Refused) { step, made -> stored(checkNotNull(made), step) }
        val answer = into(folder)
        return if (folder != null && answer == Written.Refused(Refusal.Gone)) into(null) else answer
    }

    /** Gives the note [id] another [title] or [text]; null leaves it. Goes on with [step], or begins one. */
    fun write(id: String, title: String?, text: String?, step: String?): Written =
        core.write(listOf(change("note.update", "id" to id).putOpt("body", text).putOpt("title", title)), step, Written::Refused) { open, _ -> stored(id, open) }

    /** Makes [note] again, which was deleted. Its tags may be gone by now and come back with it. */
    fun again(note: Note): Written {
        val made = begin(note.folder, note.title, note.text)
        if (made !is Written.Done) return made
        val id = made.note.id
        val rest = listOfNotNull(
            change("note.update", "id" to id, "pinned" to true).takeIf { note.pinned },
            change("note.tag", "id" to id, "add" to JSONArray(note.tags)).takeIf { note.tags.isNotEmpty() },
        )
        if (rest.isEmpty()) return made
        // it is there: neither a tag that can no longer be nor a store that fails now may have it made a second time
        return try { core.write(rest, made.step, Written::Refused) { step, _ -> stored(id, step) } as? Written.Done } catch (_: NotesFailed) { null } ?: made
    }

    /** As the store has it now: it may keep a text in another form than it was given. */
    private fun stored(id: String, step: String): Written = note(id)?.let { Written.Done(it, step) } ?: Written.Refused(Refusal.Gone)

    private fun note(o: JSONObject, path: List<String> = emptyList()) = Note(
        o.getString("id"), o.getString("title"), o.getString("body"), Instant.ofEpochMilli(o.getLong("created_at")), Instant.ofEpochMilli(o.getLong("modified_at")),
        o.getBoolean("pinned"), o.texts("tags"), o.text("folder_id"), path,
    )

    private fun old(row: LocalEntry) = Instant.ofEpochMilli(row.createdAt).let { Note(row.id, Note.titleOf(row.title), row.title, it, it) }
}
