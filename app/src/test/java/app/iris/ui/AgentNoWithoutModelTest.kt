package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.core.CoreBridge
import app.iris.lists.ListFixtures
import app.iris.local.EntryKind
import app.iris.local.LocalEntry
import app.iris.local.LocalStore
import app.iris.local.Phone.allowNotifications
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.lumo.LumoPreferences

/**
 * The model asked and is gone. "Nein, lösch die Milch nicht" then goes to the phone, whose network hears a request to delete the milk; the core
 * leaves the milk alone. The question itself may stay open: a later yes has to name the action.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AgentNoWithoutModelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() { Locale.setDefault(Locale.GERMAN); allowNotifications(context) }
    @After fun tearDown() = model.disconnect()

    private fun left() = lists.titles().toSet()
    private fun open() = JSONArray(CoreBridge.openConfirmations() ?: "[]").length()

    /** Iris asks whether to take the milk off the list; [older]: and something else was said since. */
    private fun asks(older: Boolean) {
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }
        lists.clear(); lists.fill("Milch", "Brot")
        model.connect()
        assistant = Assistant(context)
        model.calls("list_delete_items" to JSONObject().put("ids", JSONArray(listOf(lists.named("Milch"))))); model.says("Soll sie weg?")
        // taking an item off a list is a proposal, which Iris asks about in words that name what goes
        val asked = assistant.say("Lösch die Milch von der Einkaufsliste")
        assertTrue(asked.question.orEmpty(), "Milch" in asked.question.orEmpty())
        if (older) { model.says("Paris."); assistant.say("Was ist die Hauptstadt von Frankreich?") }
    }

    @Test fun aNoNeverCarriesOutWhatItIsAbout() {
        val gone = listOf({ model.online(false) }, { model.isUnreachable() }, { LumoPreferences.setEnabled(context, false) })
        for (no in NOES) for (older in listOf(false, true)) for ((i, goes) in gone.withIndex()) {
            asks(older); goes()
            val reply = assistant.say(no)
            assertEquals("$no, older=$older, gone=$i: ${reply.told}", setOf("Milch", "Brot"), left())
        }
    }

    /** The no is one, and what follows is a request the phone can carry out. */
    @Test fun aNoWithARequestBehindItDoesBoth() {
        for (older in listOf(false, true)) {
            asks(older); model.online(false)
            val reply = assistant.say("Nein, stell lieber einen Timer auf fünf Minuten")
            assertTrue(reply.told, reply.ok)
            assertEquals(1, store.all(EntryKind.TIMER).size)
            assertEquals(setOf("Milch", "Brot"), left())
        }
    }

    /** A "not" about something else is no answer. */
    @Test fun anotherRequestLeavesTheQuestionOpen() {
        for (older in listOf(false, true)) {
            asks(older); model.online(false)
            assertTrue(assistant.say("Stell einen Timer auf fünf Minuten").ok)
            assertEquals(1 to 1, store.all(EntryKind.TIMER).size to open())
        }
    }

    private companion object {
        val NOES = listOf(
            "Nein, lösch die Milch nicht", "Nein, die Milch nicht löschen", "Nein, streich die Milch nicht", "Nein, nimm die Milch nicht von der Liste",
            "Lösch die Milch doch nicht", "Lösch die Milch nicht", "Nicht löschen", "Nein, behalte die Milch", "Nee lösch die Milch nicht", "Nein", "Nein danke",
        )
    }
}
