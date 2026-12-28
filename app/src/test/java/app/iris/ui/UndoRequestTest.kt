package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.agent.FakeModel
import app.iris.assistant.Assistant
import app.iris.lists.ListFixtures
import app.iris.lists.OpenedItem
import app.iris.local.EntryKind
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

/** "Undo" takes back the whole last request, in the store the pages show; the core knows the app's entries only through the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class UndoRequestTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val lists = ListFixtures(context)
    private val model = FakeModel(context)
    private lateinit var assistant: Assistant

    @Before fun setUp() {
        Locale.setDefault(Locale.GERMAN); allowNotifications(context)
        EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }; lists.clear()
        model.connect()
        assistant = Assistant(context)
        model.calls("list_add" to ListFixtures.added("Einkauf", "Tee", "Honig"), "timer_set" to JSONObject().put("seconds", 300))
        model.says("Beides ist erledigt.")
        assistant.say("Tee und Honig auf die Liste Einkauf, und ein Timer auf fünf Minuten")
        assertEquals(setOf("Tee", "Honig") to 1, items() to timers())
    }
    @After fun tearDown() = model.disconnect()

    private fun items() = lists.titles().toSet()
    private fun timers() = store.all(EntryKind.TIMER).size

    @Test fun allOfItGoesWithTheModel() {
        model.calls("entry_undo" to JSONObject()); model.says("Zurückgenommen.")
        assistant.say("Mach das rückgängig")
        assertEquals(emptySet<String>() to 0, items() to timers())
        // the timer, both entries and the list that was made for them
        assertEquals("${model.results()}", 4, model.results().last().getJSONArray("undone").length())
    }

    @Test fun allOfItGoesWithoutTheModel() {
        model.online(false)
        assertTrue(assistant.say("Rückgängig").ok)
        assertEquals(emptySet<String>() to 0, items() to timers())
    }

    /** What the user changed on a page is theirs: then nothing goes, and Iris says why. */
    @Test fun whatTheUserChangedSinceStays() {
        lists.book.save(OpenedItem(lists.item("Tee").id, "Tee", "Einkauf"), "Grüner Tee", "Einkauf")
        model.online(false)
        val reply = assistant.say("Rückgängig")
        assertTrue(reply.text, "seitdem geändert" in reply.text)
        assertEquals(setOf("Grüner Tee", "Honig") to 1, items() to timers())
    }
}
