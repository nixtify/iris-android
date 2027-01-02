package app.iris.notes

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.core.CoreBridge
import app.iris.core.CoreWorkspace.Access
import app.iris.lists.ListFixtures
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.ui.say
import java.util.Locale
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The first start after the update that moves the notes into the core. The file is written here as the versions before left it, not by the
 * app of today: whatever way the notes are asked for first, Iris and the page have every one of them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UpdateTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val notes = NoteFixtures(context)
    private val model = FakeModel(context)
    private val before = Locale.getDefault()

    /** More than one answer to the model holds, among them equal ones, a long one and one without a time. */
    private val old: Map<String, String> = buildMap {
        for (i in 1..240) put("00000000-0000-4000-8000-%012d".format(i), "Zettel $i\nInhalt Nummer $i")
        put("11111111-0000-4000-8000-000000000001", "Milch kaufen"); put("11111111-0000-4000-8000-000000000002", "Milch kaufen")
        put("22222222-0000-4000-8000-000000000001", "Lang\n" + (1..3_000).joinToString("\n") { "Zeile $it" })
        put("kurz", "  Eingerückt\n\tund 👩‍👩‍👧 mit „Zeichen“")
    }

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); empty(); model.connect() }
    @After fun tearDown() { model.disconnect(); empty(); Locale.setDefault(before) }

    private fun empty() { notes.clear(); notes.store.all().forEach { notes.store.delete(it.id) } }

    /** The app's file as version [version] of it wrote it, with a list entry beside the notes. */
    private fun installed(version: Int) {
        LocalStore.closeForTests()
        context.deleteDatabase("iris-local.db")
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("iris-local.db").apply { parentFile!!.mkdirs() }, null).use { db ->
            val later = listOf(
                2 to ", created_at INTEGER NOT NULL DEFAULT 0",
                3 to ", remaining_ms INTEGER NOT NULL DEFAULT 0, duration_ms INTEGER NOT NULL DEFAULT 0",
                4 to ", sequence TEXT NOT NULL DEFAULT ''",
            ).filter { it.first <= version }.joinToString("") { it.second }
            db.execSQL("CREATE TABLE entries(id TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, collection_name TEXT NOT NULL, due_at INTEGER, zone TEXT NOT NULL, repeat_rule TEXT NOT NULL, pending INTEGER NOT NULL, anchor_time TEXT NOT NULL$later)")
            db.execSQL("CREATE INDEX entries_due ON entries(pending, due_at)")
            val row = "INSERT INTO entries(id, kind, title, collection_name, zone, repeat_rule, pending, anchor_time) VALUES(?, ?, ?, ?, 'Europe/Berlin', '', 1, '')"
            old.forEach { (id, text) -> db.execSQL(row, arrayOf(id, "NOTE", text, "")) }
            db.execSQL(row, arrayOf("liste", "LIST_ITEM", "Brot", "Einkauf"))
            db.version = version
        }
        CoreBridge.reset()
    }

    private lateinit var assistant: Assistant
    private fun result(tool: String, args: JSONObject): JSONObject {
        model.calls(tool to args); model.says("Gut.")
        assistant.say("Schau in meine Notizen")
        return model.results().last().also { assertTrue(it.toString().take(300), it.getBoolean("ok")) }
    }

    /** The page: every note once, with its text. */
    private fun thePageHasAll() {
        val shown = notes.book.all()
        assertEquals(Access.Full, shown.access)
        assertEquals(old, shown.notes.associate { it.id to it.text })
        assertEquals(old.size, shown.notes.size)
        assertEquals("the lists come along", listOf("Brot"), ListFixtures(context).titles())
        assertEquals("the old place is empty", emptyList<LocalEntry>(), notes.store.all())
    }

    /** The model: the folder of the old notes names every one, page by page, the search finds them, and their texts can be read. */
    private fun irisHasAll() {
        assistant = Assistant(context)
        val inbox = result("note_tree", JSONObject().put("depth", 1)).getJSONArray("folders").getJSONObject(0)
        assertEquals(old.size, inbox.getInt("total"))
        val seen = mutableListOf<String>()
        while (seen.size < old.size) {
            val lines = result("note_tree", JSONObject().put("folder", inbox.getString("path")).put("skip", seen.size)).getJSONArray("notes")
            assertTrue("nothing comes after ${seen.size}", lines.length() > 0)
            for (i in 0 until lines.length()) seen += lines.getJSONObject(i).getString("id").let { short -> old.keys.single { it.startsWith(short) } }
        }
        assertEquals(old.keys.sorted(), seen.sorted())
        val found = result("note_search", JSONObject().put("query", "Eingerückt")).getJSONArray("notes")
        assertEquals("kurz", found.getJSONObject(0).getString("id")); assertEquals(1, found.length())
        assertTrue("Zeile 3000" in result("note_read", JSONObject().put("id", "22222222").put("first", 2_990)).toString())
    }

    @Test fun irisIsAskedFirst() { installed(4); irisHasAll(); thePageHasAll() }

    @Test fun thePageIsOpenedFirst() { installed(4); thePageHasAll(); irisHasAll() }

    /** The previews of December 2026, before sequences of timers. */
    @Test fun fromTheVersionThatWasDeliveredLast() { installed(3); irisHasAll(); thePageHasAll() }

    @Test fun fromTheFirstVersionOfTheFile() { installed(1); irisHasAll(); thePageHasAll() }

    /** Without the model too: the phone answers from the same notes. */
    @Test fun offlineTheyAreThereAtOnce() {
        installed(4)
        val answer = CoreBridge.ask(context, "Lies mir meine Notizen vor", "de", System.currentTimeMillis())!!
        assertTrue(answer.text, answer.ok && "${old.size} Notizen" in answer.text)
        thePageHasAll()
    }
}
