package app.iris.notes

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.core.CoreBridge
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.assistant.Reply
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.ui.say
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The model's tools and the page work on the same notes, and one "undo" takes back all that one request did. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NoteTurnTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val notes = NoteFixtures(context)
    private val model = FakeModel(context)
    private val before = Locale.getDefault()
    private lateinit var assistant: Assistant

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); clear(); model.connect(); assistant = Assistant(context) }
    @After fun tearDown() { model.disconnect(); clear(); Locale.setDefault(before) }
    private fun clear() { notes.clear(); notes.store.all().forEach { notes.store.delete(it.id) } }

    private fun undo(): Boolean { model.calls("entry_undo" to JSONObject()); model.says("Gut."); assistant.say("Nimm das zurück"); return model.results().last().getBoolean("ok") }
    private fun writes(title: String, text: String): Reply {
        model.calls("note_create" to JSONObject().put("title", title).put("text", text)); model.says("Notiert.")
        return assistant.say("Schreib mir eine Notiz $title")
    }

    @Test fun whatTheModelWritesIsOnThePage() {
        writes("Packliste", "Zelt, Lampe")
        assertTrue(model.results().single().toString(), model.results().single().getBoolean("ok"))
        assertEquals("Packliste" to "Zelt, Lampe", notes.book.all().notes.single().let { it.title to it.text })
    }

    @Test fun whatIsWrittenOnThePageIsFoundByTheModel() {
        notes.add("Geschenkideen\nPuzzle mit 1000 Teilen")
        model.calls("note_read" to notes.named("Geschenkideen\nPuzzle mit 1000 Teilen")); model.says("Ein Puzzle.")
        assistant.say("Welche Geschenkideen hatte ich?")
        assertTrue(model.results().single().toString(), "Puzzle mit 1000 Teilen" in model.results().single().toString())
    }

    @Test fun oneUndoTakesBackTheNoteAndTheListEntry() {
        model.calls(
            "note_create" to JSONObject().put("title", "Packliste").put("text", "Zelt"),
            "list_add" to JSONObject().put("list", "Einkauf").put("items", JSONArray(listOf("Zelt"))),
        ); model.says("Beides erledigt.")
        assistant.say("Schreib eine Packliste und setz das Zelt auf die Einkaufsliste")
        assertEquals(model.results().toString(), listOf(true, true), model.results().map { it.getBoolean("ok") })
        assertTrue(undo())
        assertEquals(emptySet<String>() to 0, notes.texts() to notes.store.all(EntryKind.LIST_ITEM).size)
    }

    /** "Undo" is about what was just talked about, not about yesterday. */
    @Test fun aNewConversationTakesNothingBackOfTheOneBefore() {
        writes("Packliste", "Zelt")
        Thread.sleep(5)
        assistant = Assistant(context)
        assertFalse(undo())
        assertEquals(setOf("Zelt"), notes.texts())
    }

    /** Notes are the business of the model's own tools; reminders and lists are still tidied by the app. */
    @Test fun thePhoneAloneTakesNothingBackOfTheOneBeforeEither() {
        fun phone(text: String, beganAt: Long) = CoreBridge.ask(context, text, "de", beganAt)!!
        val now = System.currentTimeMillis()
        assertTrue(phone("Notiere Milch kaufen", now - 1_000).ok)
        phone("rückgängig", now + 60_000); assertEquals(setOf("Milch kaufen"), notes.texts())
        phone("rückgängig", now - 1_000); assertEquals(emptySet<String>(), notes.texts())
    }

    @Test fun tidyingUpLeavesTheNotesAlone() {
        notes.old("a", "zettel"); notes.store.put(LocalEntry(kind = EntryKind.LIST_ITEM, title = "milch"))
        val organizer = app.iris.assistant.EntryOrganizer(context)
        assertEquals(listOf("milch"), organizer.entriesFor("all").map { it.title })
    }
}
