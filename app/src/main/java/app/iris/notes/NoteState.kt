package app.iris.notes

import app.iris.ui.library.LongText
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** The note as it was opened, for the saved state of its page: what is stored later is compared with it. */
internal object NoteState {
    private val long = LongText("note-opened")

    fun write(note: Note): String = long.write(
        JSONObject().put("id", note.id).put("title", note.title).put("text", note.text).put("created", note.created.toString()).put("modified", note.modified.toString())
            .put("pinned", note.pinned).put("tags", JSONArray(note.tags)).toString(),
    )

    /** Null when it could not be kept. */
    fun read(saved: String): Note? = long.read(saved)?.let(::JSONObject)?.run {
        val tags = getJSONArray("tags")
        Note(getString("id"), getString("title"), getString("text"), Instant.parse(getString("created")), Instant.parse(getString("modified")), getBoolean("pinned"), List(tags.length(), tags::getString))
    }
}
