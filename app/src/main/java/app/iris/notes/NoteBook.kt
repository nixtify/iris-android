package app.iris.notes

import android.content.Context
import app.iris.core.CoreBridge
import app.iris.core.CoreWorkspace
import app.iris.core.CoreWorkspace.Access
import app.iris.core.wellFormed
import app.iris.local.LocalEntry
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject
import uniffi.iris_ffi.InternalException
import uniffi.iris_ffi.Workspace

/**
 * The notes for the pages of the app, read from and written to the core's workspace. Every function may take its time and is never called on
 * the main thread. Each change is one step that [undo] takes back. When the store cannot do it, [NotesFailed] is thrown.
 */
internal class NoteBook(private val context: Context) {
    /** All notes, the one changed last first, and what can be done with them. */
    class Shown(val notes: List<Note>, val access: Access)

    /** Old notes that are not in the workspace yet are among them, so that none is out of sight while something keeps them from moving. */
    fun all(): Shown {
        val now = CoreWorkspace.now(context)
        val kept = now.file?.let { file -> list(ask { file.query("""{"get":"notes"}""") }.getJSONArray("notes"), ::note) }.orEmpty()
        val ids = kept.mapTo(HashSet()) { it.id }
        return Shown((kept + now.old.filter { it.id !in ids }.map(::old)).sortedByDescending { it.modified }, now.access)
    }

    /**
     * Stores what was written into [before], or a new note when that is null. A blank [title] is made of the text. Where the same was changed
     * elsewhere since [before] was read, for example by Iris, [clash] says what becomes of it.
     */
    fun save(before: Note?, title: String, text: String, clash: Clash = Clash.Ask): Answer {
        val named = title.trim().ifEmpty { Note.titleOf(text) }
        if (before == null) return create(named, text)
        // somebody deleted it while it was open: what was written is not lost for that
        val row = row(before.id) ?: return create(named, text)
        val now = note(row)
        // only what is different: the rest may have been changed elsewhere in the meantime
        val body = text.takeIf { it != before.text }
        // a title that is made of the text gives way to one that somebody has given since
        val isMade = title.isBlank() && before.untitled
        val name = named.takeIf { it != before.title && !(isMade && (body == null || now.title != before.title)) }
        if (body == null && name == null) return Answer.Done(null)
        val clashes = body != null && now.text != before.text && now.text != body || name != null && now.title != before.title && now.title != name
        if (clashes && clash == Clash.Ask) return Answer.Changed(now)
        if (clashes && clash == Clash.KeepBoth) return create(named, text, row.opt("folder_id"))
        return apply(JSONObject().put("do", "note.update").put("id", before.id).putOpt("body", body).putOpt("title", name))
    }

    private fun row(id: String): JSONObject? {
        val answer = JSONObject(call { workspace().query(JSONObject().put("get", "note").put("id", id).toString()) })
        return if (answer.getBoolean("ok")) answer.getJSONObject("note") else if (answer.getString("error") == "not_found") null else throw NotesFailed(answer.getString("error"))
    }

    private fun create(title: String, text: String, folder: Any? = inbox()): Answer =
        apply(JSONObject().put("do", "note.create").put("folder_id", folder ?: JSONObject.NULL).put("title", title).put("body", text))

    /** Where the notes lie that nobody gave a place, once there are any. */
    private fun inbox(): Any? = ask { workspace().query("""{"get":"about"}""") }.opt("inbox")

    fun delete(id: String): Answer = apply(JSONObject().put("do", "note.delete").put("id", id))

    fun undo(step: String): Undone {
        val answer = JSONObject(call { workspace().undo(step) })
        if (answer.getBoolean("ok")) return Undone.Back(answer.getString("step"), list(answer.getJSONArray("lost")) { it.optString("tag").ifEmpty { it.getString("title") } }.distinct())
        return if (answer.getString("error") in setOf("changed_since", "gone")) Undone.Late else throw NotesFailed(answer.getString("error"))
    }

    private fun apply(change: JSONObject): Answer {
        val answer = JSONObject(call { workspace().apply(JSONObject().put("changes", JSONArray().put(change)).toString().wellFormed()) })
        if (answer.getBoolean("ok")) return Answer.Done(if (answer.isNull("step")) null else answer.getString("step"))
        return Answer.Refused(when (val error = answer.getString("error")) {
            "not_found" -> Refusal.Gone
            "invalid" -> if (answer.optString("fault") == "too_long") Refusal.TitleTooLong else Refusal.TitleUnusable
            else -> throw NotesFailed(error)
        })
    }

    private fun workspace(): Workspace = CoreWorkspace.ready(context) ?: throw NotesFailed("not_ready")

    private fun ask(query: () -> String): JSONObject = JSONObject(call(query)).also { if (!it.getBoolean("ok")) throw NotesFailed(it.getString("error")) }

    private fun call(what: () -> String): String = try { what() } catch (_: InternalException) { CoreBridge.reset(); throw NotesFailed("panic") }

    private fun note(o: JSONObject) = Note(
        o.getString("id"), o.getString("title"), o.getString("body"), Instant.ofEpochMilli(o.getLong("created_at")), Instant.ofEpochMilli(o.getLong("modified_at")),
        o.getBoolean("pinned"), o.getJSONArray("tags").let { tags -> List(tags.length(), tags::getString) },
    )

    private fun old(row: LocalEntry) = Instant.ofEpochMilli(row.createdAt).let { Note(row.id, Note.titleOf(row.title), row.title, it, it) }

    private fun <T> list(a: JSONArray, of: (JSONObject) -> T): List<T> = List(a.length()) { of(a.getJSONObject(it)) }
}
