package app.iris.notes

import android.content.ContentValues
import android.content.Context
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import java.io.File
import org.json.JSONObject

/** The notes of a test: nothing in the workspace, neither notes nor lists, and nothing of them in the old table. */
internal class NoteFixtures(private val context: Context) {
    /** Asked for anew each time: a test may have closed the file in between. */
    val store get() = LocalStore(context)
    val book = NoteBook(context)
    val shelf = CoreShelf(context)

    fun clear() {
        CoreBridge.reset()
        File(context.filesDir, "core").deleteRecursively()
        store.rows.delete("entries", "kind IN (?, ?)", arrayOf(EntryKind.NOTE.name, EntryKind.LIST_ITEM.name))
    }

    /** A row as the app wrote it before the core kept the notes. */
    fun old(id: String, text: String, at: Long = 1_700_000_000_000) {
        store.rows.insertOrThrow("entries", null, ContentValues().apply {
            put("id", id); put("kind", EntryKind.NOTE.name); put("title", text); put("collection_name", ""); put("zone", "Europe/Berlin")
            put("repeat_rule", ""); put("pending", 1); put("anchor_time", ""); put("created_at", at)
        })
    }

    fun oldRows(): List<String> = store.all(EntryKind.NOTE).map { it.id }

    /** Notes in the workspace, each made of its text. Their ids. */
    fun add(vararg texts: String): List<String> = texts.map { text ->
        (save(null, null, "", text) as Written.Done).note.id
    }

    /** Writes into [before], or a new note in [folder] when that is null, as a step of its own. A blank [title] is made of the text. */
    fun save(before: Note?, folder: String?, title: String, text: String): Written {
        val name = Draft(title, text).name
        val answer = if (before == null) book.begin(folder, name.orEmpty(), text) else book.write(before.id, name.takeIf { it != before.title }, text.takeIf { it != before.text }, null)
        if (answer is Written.Done) shelf.end(answer.step)
        return answer
    }

    /** How the model names the note that says [text]: by the beginning of its id. */
    fun named(text: String): JSONObject = JSONObject().put("id", book.all().notes.single { it.text == text }.id.take(8))

    /** What the notes say, in no order. One that was spoken may be nothing but a title. */
    fun texts(): Set<String> = book.all().notes.map { it.text.ifEmpty { it.title } }.toSet()

    /** While [what] runs, no row can leave the old table: like a phone that is full, or goes off, just before that. */
    fun stuck(what: () -> Unit) {
        store.rows.execSQL("CREATE TRIGGER stuck BEFORE DELETE ON entries BEGIN SELECT RAISE(ABORT, 'stuck'); END")
        try { what() } finally { store.rows.execSQL("DROP TRIGGER stuck") }
    }

    /** While [what] runs, no note can be written, also none that is open: an old one cannot leave the old table. */
    fun locked(what: () -> Unit) = stuck { old("late", "Alte Notiz"); CoreBridge.reset(); what() }
}
