package app.iris.notes

import androidx.compose.runtime.saveable.Saver
import androidx.lifecycle.ViewModel
import app.iris.ui.library.LongText
import com.anisync.android.presentation.home.Editing
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keeps the note that is open while the phone is turned, and writes down what Android needs to open it again after it has ended the app:
 * which note it was, and what was on the page.
 */
internal class OpenNotes(
    private val shelf: NoteShelf, private val background: CoroutineContext = Dispatchers.IO,
    // never cancelled: what was typed last is stored after the menu has closed
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel() {
    private var latest: OpenNote? = null

    fun of(page: Editing): OpenNote = OpenNote(page.key, page.folder, page.note, shelf, scope, background).also { latest = it }

    val saver: Saver<OpenNote, List<String>> = Saver(save = { listOf(it.key, it.place.orEmpty(), it.stored?.id.orEmpty(), long.write(written(it))) }, restore = ::again)

    private fun again(saved: List<String>): OpenNote {
        val (key, place, id, text) = saved
        latest?.let { if (it.key == key) return it }
        val page = long.read(text)?.let(::JSONObject)
        // a text that was too long to keep is read from the store
        val note = page?.optJSONObject("note")?.let(::note) ?: id.takeIf { it.isNotEmpty() }?.let { Note(it, "", "", Instant.EPOCH, Instant.EPOCH) }
        val written = page?.let { Draft(it.getString("title"), it.text("text") ?: note?.text.orEmpty()) }
        return OpenNote(key, place.ifEmpty { null }, note, shelf, scope, background, written).also { latest = it }
    }

    override fun onCleared() { latest?.close() }

    private fun written(page: OpenNote): String {
        val note = page.stored
        val now = page.draft()
        return JSONObject().put("title", now.title).putOpt("text", now.text.takeIf { it != note?.text }).putOpt("note", note?.let(::json)).toString()
    }

    private fun json(note: Note) = JSONObject().put("id", note.id).put("title", note.title).put("text", note.text).put("created", note.created.toString()).put("modified", note.modified.toString())
        .put("pinned", note.pinned).put("tags", JSONArray(note.tags)).putOpt("folder", note.folder).put("path", JSONArray(note.path))

    private fun note(o: JSONObject) = Note(
        o.getString("id"), o.getString("title"), o.getString("text"), Instant.parse(o.getString("created")), Instant.parse(o.getString("modified")),
        o.getBoolean("pinned"), o.texts("tags"), o.text("folder"), o.texts("path"),
    )

    private companion object { val long = LongText("note-page") }
}
