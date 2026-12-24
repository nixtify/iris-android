package app.iris.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.iris.assistant.Assistant
import app.iris.capabilities.HiltTestApp
import app.iris.capabilities.flashlight
import app.iris.capabilities.install
import app.iris.core.CoreBridge
import app.iris.local.EntryKind
import app.iris.local.LocalStore
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.stypox.dicio.iris.memory.MemoryStore

/**
 * "Rückgängig" without a model means the last request, also when the app carried it out without the core: then Iris says what she cannot take
 * back, and what came before stays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApp::class)
class EndToEndTestUndo {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val store = LocalStore(context)
    private val before = Locale.getDefault()
    private lateinit var assistant: Assistant

    @Before fun begin() {
        Locale.setDefault(Locale.GERMAN)
        CoreBridge.reset()
        MemoryStore.clear(context); MemoryStore.setUseMemory(context, true)
        clear()
        assistant = Assistant(context)
    }

    @After fun end() { clear(); MemoryStore.clear(context); Locale.setDefault(before) }

    private fun clear() = EntryKind.entries.forEach { kind -> store.all(kind).forEach { store.delete(it.id) } }

    private fun list() = store.all(EntryKind.LIST_ITEM).map { it.title }

    private fun stays(request: String, named: String) {
        assertTrue(assistant.say("Setz Milch auf die Einkaufsliste").ok)
        val done = assistant.say(request)
        assertTrue("$request: ${done.text}", done.ok)
        val undone = assistant.say("Rückgängig")
        assertFalse("$request: ${undone.text}", undone.ok)
        assertTrue("$request: ${undone.text}", "nicht zurücknehmen" in undone.text && named in undone.text)
        assertEquals(request, listOf("Milch"), list())
    }

    @Test fun whatIrisRemembered() = stays("Merk dir, dass ich gerne Tee trinke", "gemerkt")

    @Test fun aMediaCommand() = stays("Nächstes Lied", "am Handy")

    @Test fun anOpenedMap() = stays("Navigiere nach Musterstadt", "am Handy")

    /** By a capability, as the model has it done. */
    @Test fun theTorch() {
        context.flashlight()
        stays("Mach die Taschenlampe an", "am Handy")
    }

    /** Ends with the turn like a question, but opens an app. */
    @Test fun theAppThatRecognisesSongs() {
        context.install("Audile", "example.audile")
        stays("Erkenne das Lied", "am Handy")
    }

    @Test fun aQuestionDoesNotComeBetween() {
        assistant.say("Setz Milch auf die Einkaufsliste")
        assistant.say("Was ist 3 mal 4")
        assistant.say("Wie voll ist der Akku?")
        assertTrue(assistant.say("Rückgängig").ok)
        assertEquals(emptyList<String>(), list())
    }
}
